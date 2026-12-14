-- Only for an empty, disposable PostgreSQL database. Simulates Supabase's Auth
-- tables and request claims. Real Auth/token issuance requires staging tests.
create role anon;
create role authenticated;
create role service_role bypassrls;
create schema auth;
grant usage on schema auth to authenticated;
create table auth.users(id uuid primary key, raw_app_meta_data jsonb, encrypted_password text, banned_until timestamptz, deleted_at timestamptz);
create table auth.sessions(id uuid primary key, user_id uuid references auth.users, created_at timestamptz default now(), not_after timestamptz);
create function auth.jwt() returns jsonb language sql stable as $$select current_setting('request.jwt.claims',true)::jsonb$$;
create function auth.uid() returns uuid language sql stable as $$select (auth.jwt()->>'sub')::uuid$$;
-- Existing project dependency in 20261211142242. Each wf_* table enables RLS explicitly.
create function public.rls_auto_enable() returns void language sql as 'select null::void';
