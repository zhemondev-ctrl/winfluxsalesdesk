-- Manager roster, role-scoped and minimal; no personal contact details exposed.
alter table public.wf_members add column display_name text check(char_length(display_name) between 1 and 100);
create function wf_internal.team(p_org uuid)
returns table(user_id uuid,display_name text) language plpgsql security definer set search_path='' as $$
begin
 if auth.uid() is null or not exists(select 1 from public.wf_members m where m.org_id=p_org and m.user_id=auth.uid() and m.active and m.role='manager') then raise exception 'not_authorized' using errcode='42501'; end if;
 return query select m.user_id,coalesce(m.display_name,'Agent '||left(m.user_id::text,8)) from public.wf_members m where m.org_id=p_org and m.role='agent' and m.active order by m.display_name nulls last,m.user_id;
end; $$;
revoke all on function wf_internal.team(uuid) from public,anon,authenticated,service_role;
grant execute on function wf_internal.team(uuid) to authenticated;
create function public.wf_team(p_org uuid) returns table(user_id uuid,display_name text) language sql security invoker set search_path='' as $$select * from wf_internal.team(p_org)$$;
revoke all on function public.wf_team(uuid) from public,anon,authenticated,service_role;
grant execute on function public.wf_team(uuid) to authenticated;
