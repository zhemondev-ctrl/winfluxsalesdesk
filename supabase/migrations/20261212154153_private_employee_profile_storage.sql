-- Private profile images, uploaded by authorized administrators through the Storage API.
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values ('employee-profiles','employee-profiles',false,5242880,array['image/jpeg','image/png','image/webp'])
on conflict(id) do nothing;
create policy wf_profile_owner_read on storage.objects for select to authenticated
using (bucket_id='employee-profiles' and name=(select auth.uid())::text||'/avatar.jpg'
and exists(select 1 from public.wf_members m where m.user_id=(select auth.uid()) and m.active));
