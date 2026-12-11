-- Additive workflow API; no account or customer records seeded.
revoke execute on function public.rls_auto_enable() from public, anon, authenticated;
create schema wf_internal;
revoke all on schema wf_internal from public, anon, authenticated;
grant usage on schema wf_internal to authenticated;
create table public.wf_audit_events (
 id uuid primary key default gen_random_uuid(),
 org_id uuid not null references public.wf_organizations(id),
 actor_id uuid not null references auth.users(id),
 entity_type text not null check(entity_type in ('lead','task')),
 entity_id uuid not null,
 action text not null check(action in ('lead_created','task_assigned','task_transitioned','report_submitted')),
 created_at timestamptz not null default now()
);
create index wf_audit_org_time_idx on public.wf_audit_events(org_id,created_at desc);
alter table public.wf_audit_events enable row level security;
revoke all on public.wf_audit_events from public,anon,authenticated,service_role;
grant select on public.wf_audit_events to authenticated,service_role;
create policy wf_audit_manager_read on public.wf_audit_events for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_audit_events.org_id and m.user_id=(select auth.uid()) and m.active and m.role='manager'));
create function wf_internal.create_lead(p_org uuid,p_id uuid,p_name text,p_phone text,p_source text,p_contact_permitted boolean)
returns uuid language plpgsql security definer set search_path='' as $$
declare v_actor uuid:=auth.uid();
begin
 if v_actor is null or not exists(select 1 from public.wf_members where org_id=p_org and user_id=v_actor and active and role='manager') then raise exception 'not_authorized' using errcode='42501'; end if;
 insert into public.wf_leads(id,org_id,name,phone,source,contact_permitted) values(p_id,p_org,trim(p_name),trim(p_phone),trim(p_source),coalesce(p_contact_permitted,false));
 insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action) values(p_org,v_actor,'lead',p_id,'lead_created');
 return p_id;
end; $$;
create function wf_internal.assign_task(p_org uuid,p_lead uuid,p_task uuid,p_owner uuid,p_kind text,p_due timestamptz,p_version bigint)
returns uuid language plpgsql security definer set search_path='' as $$
declare v_actor uuid:=auth.uid(); v_lead public.wf_leads%rowtype;
begin
 if v_actor is null or not exists(select 1 from public.wf_members where org_id=p_org and user_id=v_actor and active and role='manager') then raise exception 'not_authorized' using errcode='42501'; end if;
 if not exists(select 1 from public.wf_members where org_id=p_org and user_id=p_owner and active and role='agent') then raise exception 'invalid_owner'; end if;
 select * into v_lead from public.wf_leads where org_id=p_org and id=p_lead for update;
 if not found then raise exception 'lead_not_found'; end if;
 if v_lead.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
 if v_lead.stage in ('closed','lost') then raise exception 'lead_closed'; end if;
 if p_kind in ('contact','follow_up','visit','proposal') and not v_lead.contact_permitted then raise exception 'contact_not_permitted'; end if;
 if p_due is null or p_due<=now() then raise exception 'invalid_due_date'; end if;
 if v_lead.owner_id is distinct from p_owner and exists(select 1 from public.wf_tasks where org_id=p_org and lead_id=p_lead and status<>'completed') then raise exception 'open_tasks_exist'; end if;
 insert into public.wf_tasks(id,org_id,lead_id,owner_id,assigned_by,kind,due_at) values(p_task,p_org,p_lead,p_owner,v_actor,p_kind,p_due);
 update public.wf_leads set owner_id=p_owner,stage=case when stage='new' then 'assigned' else stage end,version=version+1 where org_id=p_org and id=p_lead;
 insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action) values(p_org,v_actor,'task',p_task,'task_assigned');
 return p_task;
end; $$;
create function wf_internal.transition_task(p_org uuid,p_task uuid,p_version bigint,p_status text)
returns bigint language plpgsql security definer set search_path='' as $$
declare v_actor uuid:=auth.uid(); v_role text; v_task public.wf_tasks%rowtype;
begin
 select role into v_role from public.wf_members where org_id=p_org and user_id=v_actor and active;
 if v_actor is null or v_role is null or v_role not in ('manager','agent') then raise exception 'not_authorized' using errcode='42501'; end if;
 select * into v_task from public.wf_tasks where org_id=p_org and id=p_task for update;
 if not found or (v_role='agent' and v_task.owner_id<>v_actor) then raise exception 'not_authorized' using errcode='42501'; end if;
 if v_task.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
 if not coalesce((v_role='agent' and v_task.status in ('assigned','revision') and p_status='accepted') or (v_role='manager' and v_task.status='submitted' and p_status in ('revision','completed')),false) then raise exception 'invalid_transition'; end if;
 update public.wf_tasks set status=p_status,version=version+1 where org_id=p_org and id=p_task;
 insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action) values(p_org,v_actor,'task',p_task,'task_transitioned');
 return v_task.version+1;
end; $$;
create function wf_internal.submit_report(p_org uuid,p_task uuid,p_report uuid,p_version bigint,p_note text,p_outcome text,p_next timestamptz)
returns uuid language plpgsql security definer set search_path='' as $$
declare v_actor uuid:=auth.uid(); v_task public.wf_tasks%rowtype;
begin
 if v_actor is null or not exists(select 1 from public.wf_members where org_id=p_org and user_id=v_actor and active and role='agent') then raise exception 'not_authorized' using errcode='42501'; end if;
 select * into v_task from public.wf_tasks where org_id=p_org and id=p_task and owner_id=v_actor for update;
 if not found then raise exception 'not_authorized' using errcode='42501'; end if;
 if v_task.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
 if v_task.status<>'accepted' then raise exception 'invalid_transition'; end if;
 if p_outcome='follow_up' and (p_next is null or p_next<=now()) then raise exception 'invalid_follow_up'; end if;
 insert into public.wf_reports(id,org_id,task_id,author_id,reviewed_note,outcome,next_action_at) values(p_report,p_org,p_task,v_actor,trim(p_note),p_outcome,p_next);
 update public.wf_tasks set status='submitted',version=version+1 where org_id=p_org and id=p_task;
 insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action) values(p_org,v_actor,'task',p_task,'report_submitted');
 return p_report;
end; $$;
create function public.wf_create_lead(p_org uuid,p_id uuid,p_name text,p_phone text,p_source text,p_contact_permitted boolean default false) returns uuid language sql security invoker set search_path='' as $$select wf_internal.create_lead(p_org,p_id,p_name,p_phone,p_source,p_contact_permitted)$$;
create function public.wf_assign_task(p_org uuid,p_lead uuid,p_task uuid,p_owner uuid,p_kind text,p_due timestamptz,p_version bigint) returns uuid language sql security invoker set search_path='' as $$select wf_internal.assign_task(p_org,p_lead,p_task,p_owner,p_kind,p_due,p_version)$$;
create function public.wf_transition_task(p_org uuid,p_task uuid,p_version bigint,p_status text) returns bigint language sql security invoker set search_path='' as $$select wf_internal.transition_task(p_org,p_task,p_version,p_status)$$;
create function public.wf_submit_report(p_org uuid,p_task uuid,p_report uuid,p_version bigint,p_note text,p_outcome text,p_next timestamptz default null) returns uuid language sql security invoker set search_path='' as $$select wf_internal.submit_report(p_org,p_task,p_report,p_version,p_note,p_outcome,p_next)$$;
revoke all on all functions in schema wf_internal from public,anon,authenticated,service_role;
grant execute on all functions in schema wf_internal to authenticated;
revoke all on function public.wf_create_lead(uuid,uuid,text,text,text,boolean),public.wf_assign_task(uuid,uuid,uuid,uuid,text,timestamptz,bigint),public.wf_transition_task(uuid,uuid,bigint,text),public.wf_submit_report(uuid,uuid,uuid,bigint,text,text,timestamptz) from public,anon,authenticated,service_role;
grant execute on function public.wf_create_lead(uuid,uuid,text,text,text,boolean),public.wf_assign_task(uuid,uuid,uuid,uuid,text,timestamptz,bigint),public.wf_transition_task(uuid,uuid,bigint,text),public.wf_submit_report(uuid,uuid,uuid,bigint,text,text,timestamptz) to authenticated;
