-- WinFlux P0/P1: additive, no customer data, no account seeding.
create table public.wf_organizations (
 id uuid primary key default gen_random_uuid(), name text not null check (char_length(name) between 1 and 150), created_at timestamptz not null default now()
);
create table public.wf_members (
 org_id uuid not null references public.wf_organizations(id), user_id uuid not null references auth.users(id), role text not null check (role in ('manager','agent','client')), active boolean not null default true, primary key(org_id,user_id)
);
create index wf_members_user_idx on public.wf_members(user_id,org_id);
create table public.wf_leads (
 id uuid primary key default gen_random_uuid(), org_id uuid not null references public.wf_organizations(id), name text not null check (char_length(name) between 1 and 150), phone text not null check (phone ~ '^\+[1-9][0-9]{7,14}$'), source text not null check (char_length(source) between 1 and 100), contact_permitted boolean not null default false, owner_id uuid, stage text not null default 'new' check (stage in ('new','assigned','contacted','qualified','visit','proposal','closed','lost')), version bigint not null default 0 check(version>=0), created_at timestamptz not null default now(), unique(org_id,id), unique(org_id,phone), foreign key(org_id,owner_id) references public.wf_members(org_id,user_id)
);
create index wf_leads_owner_idx on public.wf_leads(org_id,owner_id,stage);
create table public.wf_tasks (
 id uuid primary key default gen_random_uuid(), org_id uuid not null, lead_id uuid not null, owner_id uuid not null, assigned_by uuid not null, kind text not null check(kind in ('contact','follow_up','visit','proposal','training','sale_review')), status text not null default 'assigned' check(status in ('assigned','accepted','submitted','revision','completed')), due_at timestamptz not null, version bigint not null default 0 check(version>=0), created_at timestamptz not null default now(), unique(org_id,id), foreign key(org_id,lead_id) references public.wf_leads(org_id,id), foreign key(org_id,owner_id) references public.wf_members(org_id,user_id), foreign key(org_id,assigned_by) references public.wf_members(org_id,user_id)
);
create index wf_tasks_owner_due_idx on public.wf_tasks(org_id,owner_id,status,due_at);
create index wf_tasks_lead_idx on public.wf_tasks(org_id,lead_id);
create index wf_tasks_assigner_idx on public.wf_tasks(org_id,assigned_by);
create table public.wf_reports (
 id uuid primary key default gen_random_uuid(), org_id uuid not null, task_id uuid not null, author_id uuid not null, reviewed_note text not null check(char_length(reviewed_note) between 1 and 4000), outcome text not null check(outcome in ('connected','not_reached','follow_up','declined','other')), next_action_at timestamptz, created_at timestamptz not null default now(), foreign key(org_id,task_id) references public.wf_tasks(org_id,id), foreign key(org_id,author_id) references public.wf_members(org_id,user_id)
);
create index wf_reports_task_idx on public.wf_reports(org_id,task_id);
create index wf_reports_author_idx on public.wf_reports(org_id,author_id);
create table public.wf_properties (
 id uuid primary key default gen_random_uuid(), org_id uuid not null references public.wf_organizations(id), title text not null check(char_length(title) between 1 and 150), area text not null check(char_length(area) between 1 and 150), kind text not null check(kind in ('apartment','plot','commercial')), size_sqft numeric(12,2) not null check(size_sqft>0), asking_bdt numeric(16,2) not null check(asking_bdt>0), status text not null default 'draft' check(status in ('draft','available','reserved','sold','archived')), created_at timestamptz not null default now()
);
create index wf_properties_org_status_idx on public.wf_properties(org_id,status);
alter table public.wf_organizations enable row level security;
alter table public.wf_members enable row level security;
alter table public.wf_leads enable row level security;
alter table public.wf_tasks enable row level security;
alter table public.wf_reports enable row level security;
alter table public.wf_properties enable row level security;
revoke all on public.wf_organizations,public.wf_members,public.wf_leads,public.wf_tasks,public.wf_reports,public.wf_properties from public,anon,authenticated,service_role;
grant select on public.wf_organizations,public.wf_members,public.wf_leads,public.wf_tasks,public.wf_reports,public.wf_properties to authenticated;
grant select,insert,update on public.wf_organizations,public.wf_members,public.wf_leads,public.wf_tasks,public.wf_reports,public.wf_properties to service_role;
create policy wf_member_self_read on public.wf_members for select to authenticated using(user_id=(select auth.uid()) and active);
create policy wf_org_read on public.wf_organizations for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_organizations.id and m.user_id=(select auth.uid()) and m.active));
create policy wf_lead_read on public.wf_leads for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_leads.org_id and m.user_id=(select auth.uid()) and m.active and (m.role='manager' or (m.role='agent' and wf_leads.owner_id=m.user_id))));
create policy wf_task_read on public.wf_tasks for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_tasks.org_id and m.user_id=(select auth.uid()) and m.active and (m.role='manager' or (m.role='agent' and wf_tasks.owner_id=m.user_id))));
create policy wf_report_read on public.wf_reports for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_reports.org_id and m.user_id=(select auth.uid()) and m.active and (m.role='manager' or (m.role='agent' and wf_reports.author_id=m.user_id and exists(select 1 from public.wf_tasks t where t.org_id=wf_reports.org_id and t.id=wf_reports.task_id and t.owner_id=m.user_id)))));
create policy wf_property_read on public.wf_properties for select to authenticated using(exists(select 1 from public.wf_members m where m.org_id=wf_properties.org_id and m.user_id=(select auth.uid()) and m.active and (m.role='manager' or (m.role='agent' and wf_properties.status='available'))));
