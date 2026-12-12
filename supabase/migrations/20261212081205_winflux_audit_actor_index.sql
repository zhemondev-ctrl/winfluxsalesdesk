SET LOCAL lock_timeout = '5s';
CREATE INDEX IF NOT EXISTS wf_audit_events_actor_id_idx ON public.wf_audit_events (actor_id);
