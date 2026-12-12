grant usage on schema winflux_internal to service_role;
grant select(employee_id,display_name,requested_role) on winflux_internal.pending_employee_contacts to service_role;
create function public.wf_employee_provision_lookup(p_manager uuid,p_job text)
returns table(org_id uuid, employee_id text, display_name text)
language sql stable security invoker set search_path=''
as $$
 select m.org_id,r.employee_id,r.display_name
 from public.wf_members m join public.wf_organizations o on o.id=m.org_id
 cross join winflux_internal.pending_employee_contacts r
 where m.user_id=p_manager and m.role='manager' and m.active
 and o.name='Winstone Properties Ltd.'
 and r.employee_id=p_job and r.requested_role='agent'
 and r.display_name is not null and char_length(r.display_name) between 1 and 100
 and p_job ~ '^WIN[0-9]{4}$'
$$;
revoke all on function public.wf_employee_provision_lookup(uuid,text) from public,anon,authenticated;
grant execute on function public.wf_employee_provision_lookup(uuid,text) to service_role;
