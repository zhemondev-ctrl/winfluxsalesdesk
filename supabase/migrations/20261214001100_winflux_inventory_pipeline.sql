-- Stop on hosted extensions to the audit vocabulary instead of removing them.
do $guard$
begin
  if (select count(*) from pg_catalog.pg_constraint
      where conrelid='public.wf_audit_events'::regclass and
        (conname,md5(pg_get_constraintdef(oid))) in (
          ('wf_audit_events_entity_type_check','9ce0bae5d7069232481ba044ab73ee74'),
          ('wf_audit_events_action_check','93de997e44d318693abc033dae6a3209')
        )) <> 2 then
    raise exception 'Reconcile audit constraints before migration';
  end if;
end;
$guard$;

-- Expand existing audit constraints without changing historical records.
alter table public.wf_audit_events
  drop constraint wf_audit_events_entity_type_check,
  drop constraint wf_audit_events_action_check,
  add constraint wf_audit_events_entity_type_check check(entity_type in ('lead','task','property')),
  add constraint wf_audit_events_action_check check(action in
    ('lead_created','task_assigned','task_transitioned','report_submitted','lead_advanced','property_created')),
  add column previous_state text,
  add column next_state text;

create function wf_internal.advance_lead(p_org uuid,p_lead uuid,p_version bigint,p_stage text)
returns bigint language plpgsql security definer set search_path = '' as $$
declare v_lead public.wf_leads%rowtype;
begin
  perform wf_internal.require_employee(p_org,'manager');
  select * into v_lead from public.wf_leads where org_id=p_org and id=p_lead for update;
  if not found then raise exception 'lead_not_found'; end if;
  if v_lead.version is distinct from p_version then raise exception 'stale_version' using errcode='40001'; end if;
  if p_stage='lost' and v_lead.stage not in ('lost','closed') then
    if exists(select from public.wf_tasks where org_id=p_org and lead_id=p_lead and status<>'completed') then
      raise exception 'open_tasks_exist';
    end if;
  elsif p_stage is null or p_stage is distinct from (
    case v_lead.stage when 'assigned' then 'contacted' when 'contacted' then 'qualified'
      when 'qualified' then 'visit' when 'visit' then 'proposal' end
  ) then
    -- A verified sale cannot be declared through a stage change.
    raise exception 'invalid_transition';
  end if;
  update public.wf_leads set stage=p_stage,version=version+1 where org_id=p_org and id=p_lead;
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action,previous_state,next_state)
    values(p_org,auth.uid(),'lead',p_lead,'lead_advanced',v_lead.stage,p_stage);
  return v_lead.version+1;
end;
$$;

create function wf_internal.create_property(p_org uuid,p_id uuid,p_title text,p_area text,p_kind text,p_size_sqft numeric,p_asking_bdt numeric)
returns uuid language plpgsql security definer set search_path = '' as $$
begin
  perform wf_internal.require_employee(p_org,'manager');
  if p_title !~ '[^[:space:]]' or p_area !~ '[^[:space:]]'
    or not (p_size_sqft between 0.01 and 9999999999.99 and p_asking_bdt between 0.01 and 99999999999999.99)
    or trunc(p_size_sqft,2)<>p_size_sqft or trunc(p_asking_bdt,2)<>p_asking_bdt then
    raise exception 'invalid_property';
  end if;
  insert into public.wf_properties(id,org_id,title,area,kind,size_sqft,asking_bdt,status)
    values(p_id,p_org,trim(p_title),trim(p_area),p_kind,p_size_sqft,p_asking_bdt,'available')
    on conflict(id) do nothing;
  if not found then
    if exists(select from public.wf_properties where org_id=p_org and id=p_id and title=trim(p_title)
      and area=trim(p_area) and kind=p_kind and size_sqft=p_size_sqft and asking_bdt=p_asking_bdt
      and status='available') then return p_id; end if;
    raise exception 'duplicate_property' using errcode='23505';
  end if;
  insert into public.wf_audit_events(org_id,actor_id,entity_type,entity_id,action,next_state)
    values(p_org,auth.uid(),'property',p_id,'property_created','available');
  return p_id;
end;
$$;

create function public.wf_create_property(p_org uuid,p_id uuid,p_title text,p_area text,p_kind text,p_size_sqft numeric,p_asking_bdt numeric)
returns uuid language sql security invoker set search_path = '' as $$
  select wf_internal.create_property(p_org,p_id,p_title,p_area,p_kind,p_size_sqft,p_asking_bdt)
$$;
create function public.wf_advance_lead(p_org uuid,p_lead uuid,p_version bigint,p_stage text)
returns bigint language sql security invoker set search_path = '' as $$
  select wf_internal.advance_lead(p_org,p_lead,p_version,p_stage)
$$;
revoke all on function public.wf_create_property(uuid,uuid,text,text,text,numeric,numeric),
  wf_internal.create_property(uuid,uuid,text,text,text,numeric,numeric),
  public.wf_advance_lead(uuid,uuid,bigint,text), wf_internal.advance_lead(uuid,uuid,bigint,text)
  from public, anon, authenticated, service_role;
grant execute on function public.wf_create_property(uuid,uuid,text,text,text,numeric,numeric),
  wf_internal.create_property(uuid,uuid,text,text,text,numeric,numeric),
  public.wf_advance_lead(uuid,uuid,bigint,text), wf_internal.advance_lead(uuid,uuid,bigint,text)
  to authenticated;
