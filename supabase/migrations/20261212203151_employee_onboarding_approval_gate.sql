create table winflux_internal.employee_onboarding (
  org_id uuid not null,
  user_id uuid not null,
  employee_id text not null references winflux_internal.pending_employee_contacts(employee_id),
  status text not null default 'pending' check(status in ('pending','ready','approved')),
  staged_at timestamptz not null default now(),
  password_changed_at timestamptz,
  approved_at timestamptz,
  approved_by uuid references auth.users(id),
  primary key(org_id,user_id),
  unique(employee_id),
  unique(user_id),
  foreign key(org_id,user_id) references public.wf_members(org_id,user_id),
  check((status='pending' and password_changed_at is null and approved_at is null and approved_by is null)
    or (status='ready' and password_changed_at is not null and approved_at is null and approved_by is null)
    or (status='approved' and password_changed_at is not null and approved_at is not null and approved_by is not null))
);
alter table winflux_internal.employee_onboarding enable row level security;
revoke all on winflux_internal.employee_onboarding from public,anon,authenticated;
grant select,insert,update on winflux_internal.employee_onboarding to service_role;
create function public.wf_employee_stage(p_manager uuid,p_job text,p_user uuid)
returns boolean language plpgsql security invoker set search_path='' as $$
declare r record;
begin
 select * into strict r from public.wf_employee_provision_lookup(p_manager,p_job);
 if not exists(select 1 from public.wf_members m where m.org_id=r.org_id and m.user_id=p_manager and m.role='manager' and m.active for share) then raise exception 'not_authorized' using errcode='42501'; end if;
 insert into public.wf_members(org_id,user_id,role,active,display_name)
 values(r.org_id,p_user,'agent',false,r.display_name);
 insert into winflux_internal.employee_onboarding(org_id,user_id,employee_id) values(r.org_id,p_user,p_job);
 return true;
end;$$;
create function public.wf_employee_onboarding_status(p_user uuid)
returns text language sql stable security invoker set search_path='' as $$
 select coalesce((select o.status from winflux_internal.employee_onboarding o where o.user_id=p_user),'unknown')
$$;
create function public.wf_employee_password_completed(p_user uuid)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
 update winflux_internal.employee_onboarding o set status='ready',password_changed_at=clock_timestamp()
 where o.user_id=p_user and o.status='pending' and exists(select 1 from public.wf_members m where m.org_id=o.org_id and m.user_id=o.user_id and m.role='agent' and not m.active);
 return found;
end;$$;
create function public.wf_employee_approve(p_manager uuid,p_job text)
returns boolean language plpgsql security invoker set search_path='' as $$
declare v_org uuid; v_user uuid;
begin
 select r.org_id into strict v_org from public.wf_employee_provision_lookup(p_manager,p_job) r;
 if not exists(select 1 from public.wf_members m where m.org_id=v_org and m.user_id=p_manager and m.role='manager' and m.active for share) then raise exception 'not_authorized' using errcode='42501'; end if;
 select o.user_id into v_user from winflux_internal.employee_onboarding o where o.org_id=v_org and o.employee_id=p_job and o.status='ready' for update;
 if not found then return false; end if;
 update public.wf_members m set active=true where m.org_id=v_org and m.user_id=v_user and m.role='agent' and not m.active;
 if not found then return false; end if;
 update winflux_internal.employee_onboarding o set status='approved',approved_at=clock_timestamp(),approved_by=p_manager where o.org_id=v_org and o.user_id=v_user;
 return true;
end;$$;
revoke all on function public.wf_employee_stage(uuid,text,uuid),public.wf_employee_onboarding_status(uuid),public.wf_employee_password_completed(uuid),public.wf_employee_approve(uuid,text) from public,anon,authenticated;
grant execute on function public.wf_employee_stage(uuid,text,uuid),public.wf_employee_onboarding_status(uuid),public.wf_employee_password_completed(uuid),public.wf_employee_approve(uuid,text) to service_role;
