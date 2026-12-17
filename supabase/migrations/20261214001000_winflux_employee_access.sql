-- Staging gate: reconcile all later hosted migrations and the existing
-- administrator-managed onboarding contract before rollout. The optional Auth
-- metadata flag here never grants membership or invokes activation functions.
-- Fingerprint the checked-in Dec 11 bodies (pg_proc.prosrc) to detect drift.
do $guard$
declare expected record;
begin
  for expected in select * from (values
    ('wf_internal.create_lead(uuid,uuid,text,text,text,boolean)','6c0761e8cef10e23be58f5f46b62a82b'),
    ('wf_internal.assign_task(uuid,uuid,uuid,uuid,text,timestamptz,bigint)','94d75dd6c031428a9307487baaccc659'),
    ('wf_internal.transition_task(uuid,uuid,bigint,text)','4ea9868053f9cd9935914d739ed7b6d1'),
    ('wf_internal.submit_report(uuid,uuid,uuid,bigint,text,text,timestamptz)','e969cecf3205ea994aca46833c1d9c34'),
    ('wf_internal.team(uuid)','f70435acfa66d3c1d422df1f7fd24092')
  ) as baseline(signature,digest) loop
    if not exists (select from pg_catalog.pg_proc where oid=to_regprocedure(expected.signature)
      and prosecdef and md5(prosrc)=expected.digest) then
      raise exception 'Reconcile RPC drift before migration: %', expected.signature;
    end if;
  end loop;
  if not exists (select from information_schema.columns where table_schema='auth'
      and table_name='sessions' and column_name='not_after') then
    raise exception 'Reconcile auth.sessions schema before migration';
  end if;
end;
$guard$;

-- Admin provisioning sets raw_app_meta_data.wf_must_change_password = true.
-- Never accept a user_metadata flag. Require a new session after rotation.
create function wf_internal.password_changed()
returns trigger language plpgsql security invoker set search_path = '' as $$
begin
  new.raw_app_meta_data := new.raw_app_meta_data ||
    jsonb_build_object('wf_must_change_password', false, 'wf_changed_at', clock_timestamp());
  return new;
end;
$$;
revoke all on function wf_internal.password_changed() from public, anon, authenticated, service_role;
create trigger wf_password_changed before update of encrypted_password on auth.users
for each row when (
  old.raw_app_meta_data->>'wf_must_change_password' = 'true'
  and new.raw_app_meta_data->>'wf_must_change_password' = 'true'
  and new.encrypted_password is distinct from old.encrypted_password
  and coalesce(new.encrypted_password,'') <> ''
) execute function wf_internal.password_changed();

create function wf_internal.employee_ready()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists(
    select from auth.users u
    join auth.sessions s on s.user_id = u.id
    where u.id = auth.uid()
      and s.id = (auth.jwt()->>'session_id')::uuid
      and (s.not_after is null or s.not_after > now())
      and (u.banned_until is null or u.banned_until <= now())
      and u.deleted_at is null
      and coalesce(u.raw_app_meta_data->>'wf_must_change_password','false') = 'false'
      and coalesce(auth.jwt()->'app_metadata'->>'wf_must_change_password','false') = 'false'
      and s.created_at > coalesce((u.raw_app_meta_data->>'wf_changed_at')::timestamptz,'-infinity')
  )
$$;
revoke all on function wf_internal.employee_ready() from public, anon, authenticated, service_role;
grant execute on function wf_internal.employee_ready() to authenticated;

-- All CRM read policies depend on an RLS-visible wf_members row.
create policy wf_session_required on public.wf_members as restrictive for select to authenticated
using ((select wf_internal.employee_ready()));

-- Definer RPCs bypass RLS. Check the same session and lock the caller's
-- membership for the duration of the operation, including direct helper calls.
create function wf_internal.require_employee(p_org uuid, p_role text default null)
returns text language plpgsql security definer set search_path = '' as $$
declare v_role text;
begin
  if not wf_internal.employee_ready() then
    raise exception 'not_authorized' using errcode='42501';
  end if;
  select role into v_role from public.wf_members
    where org_id = p_org and user_id = auth.uid() and active and role in ('manager','agent')
    for share;
  if not found or (p_role is not null and p_role <> v_role) then
    raise exception 'not_authorized' using errcode='42501';
  end if;
  return v_role;
end;
$$;
revoke all on function wf_internal.require_employee(uuid,text) from public, anon, authenticated, service_role;

create or replace function wf_internal.team(p_org uuid)
returns table(user_id uuid, display_name text)
language plpgsql security definer set search_path = '' as $$
begin
  perform wf_internal.require_employee(p_org,'manager');
  return query select m.user_id, coalesce(m.display_name,'Agent '||left(m.user_id::text,8))
    from public.wf_members m where m.org_id=p_org and m.role='agent' and m.active
    order by m.display_name nulls last,m.user_id;
end;
$$;

create or replace function wf_internal.create_lead(p_org uuid,p_id uuid,p_name text,p_phone text,p_source text,p_contact_permitted boolean)
returns uuid language plpgsql security definer set search_path = '' as $$
begin
  perform wf_internal.require_employee(p_org,'manager');
  if p_name !~ '[^[:space:]]' or p_source !~ '[^[:space:]]' then
    raise exception 'missing_lead_details';
  end if;
  insert into public.wf_leads(id,org_id,name,phone,source,contact_permitted)
    values(p_id,p_org,trim(p_name),trim(p_phone),trim(p_source),coalesce(p_contact_permitted,false));
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action)
    values(p_org,auth.uid(),'lead',p_id,'lead_created');
  return p_id;
end;
$$;

create or replace function wf_internal.assign_task(p_org uuid,p_lead uuid,p_task uuid,p_owner uuid,p_kind text,p_due timestamptz,p_version bigint)
returns uuid language plpgsql security definer set search_path = '' as $$
declare v_lead public.wf_leads%rowtype;
begin
  perform wf_internal.require_employee(p_org,'manager');
  perform 1 from public.wf_members where org_id=p_org and user_id=p_owner and active and role='agent' for share;
  if not found then raise exception 'invalid_owner'; end if;
  select * into v_lead from public.wf_leads where org_id=p_org and id=p_lead for update;
  if not found then raise exception 'lead_not_found'; end if;
  if v_lead.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
  if v_lead.stage in ('closed','lost') then raise exception 'lead_closed'; end if;
  if p_kind in ('contact','follow_up','visit','proposal') and not v_lead.contact_permitted then raise exception 'contact_not_permitted'; end if;
  if p_due is null or not isfinite(p_due) or p_due<=now() then raise exception 'invalid_due_date'; end if;
  if v_lead.owner_id is distinct from p_owner and exists(
    select from public.wf_tasks where org_id=p_org and lead_id=p_lead and status<>'completed'
  ) then raise exception 'open_tasks_exist'; end if;
  if exists(select from public.wf_tasks where org_id=p_org and lead_id=p_lead and owner_id=p_owner
    and kind=p_kind and due_at=p_due and status<>'completed') then
    raise exception 'duplicate_task' using errcode='23505';
  end if;
  insert into public.wf_tasks(id,org_id,lead_id,owner_id,assigned_by,kind,due_at)
    values(p_task,p_org,p_lead,p_owner,auth.uid(),p_kind,p_due);
  update public.wf_leads set owner_id=p_owner,stage=case when stage='new' then 'assigned' else stage end,
    version=version+1 where org_id=p_org and id=p_lead;
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action)
    values(p_org,auth.uid(),'task',p_task,'task_assigned');
  return p_task;
end;
$$;

-- Nullable for historic tasks. No rewrites of existing reports.
alter table public.wf_tasks add column latest_report_id uuid references public.wf_reports(id);
-- Exact report receipts can be replayed after an ambiguous network response.
-- Historic rows lack the original version and are not eligible for replay.
alter table public.wf_reports add column submitted_from_version bigint check (submitted_from_version >= 0);

create or replace function wf_internal.submit_report(p_org uuid,p_task uuid,p_report uuid,p_version bigint,p_note text,p_outcome text,p_next timestamptz)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  v_task public.wf_tasks%rowtype;
  v_saved public.wf_reports%rowtype;
begin
  perform wf_internal.require_employee(p_org,'agent');
  select * into v_task from public.wf_tasks where org_id=p_org and id=p_task and owner_id=auth.uid() for update;
  if not found then raise exception 'not_authorized' using errcode='42501'; end if;
  -- Scope is checked before the receipt; another agent cannot replay it.
  select * into v_saved from public.wf_reports
    where id=p_report and org_id=p_org and task_id=p_task and author_id=auth.uid();
  if found then
    if v_saved.submitted_from_version is not null and
      row(v_saved.submitted_from_version,v_saved.reviewed_note,v_saved.outcome,v_saved.next_action_at)
        is not distinct from row(p_version,trim(p_note),p_outcome,p_next) then
      return v_saved.id;
    end if;
    raise exception 'report_request_changed' using errcode='23505';
  end if;
  if v_task.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
  if v_task.status<>'accepted' then raise exception 'invalid_transition'; end if;
  -- Do not submit new work against a lead moved after the task was opened.
  perform 1 from public.wf_leads where org_id=p_org and id=v_task.lead_id
    and owner_id=v_task.owner_id for share;
  if not found then raise exception 'lead_reassigned' using errcode='42501'; end if;
  if coalesce(p_note,'') !~ '[^[:space:]]' then raise exception 'empty_report'; end if;
  if (p_outcome='follow_up' and (p_next is null or not isfinite(p_next) or p_next<=now()))
    or (p_outcome<>'follow_up' and p_next is not null) then raise exception 'invalid_follow_up'; end if;
  insert into public.wf_reports(id,org_id,task_id,author_id,reviewed_note,outcome,next_action_at,submitted_from_version)
    values(p_report,p_org,p_task,auth.uid(),trim(p_note),p_outcome,p_next,p_version);
  update public.wf_tasks set status='submitted',version=version+1,latest_report_id=p_report
    where org_id=p_org and id=p_task;
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action)
    values(p_org,auth.uid(),'task',p_task,'report_submitted');
  return p_report;
end;
$$;

create or replace function wf_internal.transition_task(p_org uuid,p_task uuid,p_version bigint,p_status text)
returns bigint language plpgsql security definer set search_path = '' as $$
declare
  v_role text := wf_internal.require_employee(p_org);
  v_task public.wf_tasks%rowtype;
  v_report public.wf_reports%rowtype;
  v_version bigint;
begin
  select * into v_task from public.wf_tasks where org_id=p_org and id=p_task
    and (v_role='manager' or owner_id=auth.uid()) for update;
  if not found then raise exception 'not_authorized' using errcode='42501'; end if;
  if v_task.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
  if not coalesce((v_role='agent' and v_task.status in ('assigned','revision') and p_status='accepted')
    or (v_role='manager' and v_task.status='submitted' and p_status in ('revision','completed')),false)
    then raise exception 'invalid_transition'; end if;

  if p_status='completed' then
    select * into v_report from public.wf_reports where org_id=p_org and task_id=p_task
      and author_id=v_task.owner_id and (v_task.latest_report_id is null or id=v_task.latest_report_id)
      order by created_at desc, id desc limit 1;
    if not found then raise exception 'missing_report'; end if;
    if v_report.outcome='follow_up' then
      -- Atomic with approval. A failed assignment leaves the report in review.
      select version into v_version from public.wf_leads
        where org_id=p_org and id=v_task.lead_id and owner_id=v_task.owner_id for update;
      if not found then raise exception 'lead_reassigned'; end if;
      perform wf_internal.assign_task(p_org,v_task.lead_id,gen_random_uuid(),v_task.owner_id,
        'follow_up',v_report.next_action_at,v_version);
    end if;
  end if;
  update public.wf_tasks set status=p_status,version=version+1 where org_id=p_org and id=p_task;
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action)
    values(p_org,auth.uid(),'task',p_task,'task_transitioned');
  return v_task.version+1;
end;
$$;
