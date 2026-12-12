-- Run only as an authorized database operator on an approved test instance.
-- This test exercises the RPC contract with entirely synthetic identities.
-- No persistent records are created; any test failure rolls back the nested block.
DO $audit$
DECLARE
  o uuid := gen_random_uuid();
  m uuid := gen_random_uuid();
  a uuid := gen_random_uuid();
  outsider uuid := gen_random_uuid();
  l uuid := gen_random_uuid();
  t uuid := gen_random_uuid();
  r uuid := gen_random_uuid();
  ok boolean := false;
  denied boolean := false;
  stale boolean := false;
BEGIN
  BEGIN
    INSERT INTO auth.users(id) VALUES(m),(a),(outsider);
    INSERT INTO public.wf_organizations(id,name) VALUES(o,'Synthetic rollback tenant');
    INSERT INTO public.wf_members(org_id,user_id,role,display_name)
      VALUES(o,m,'manager','Test Manager'),(o,a,'agent','Test Agent');
    PERFORM set_config('request.jwt.claim.sub',m::text,true);
    SET LOCAL ROLE authenticated;
    PERFORM public.wf_create_lead(o,l,'Synthetic audit lead','+12025550101','audit',false);
    IF NOT EXISTS (SELECT 1 FROM public.wf_team(o) WHERE user_id=a) THEN
      RAISE EXCEPTION 'team lookup failed';
    END IF;
    PERFORM public.wf_assign_task(o,l,t,a,'training',now()+interval '1 day',0);
    PERFORM set_config('request.jwt.claim.sub',a::text,true);
    PERFORM public.wf_transition_task(o,t,0,'accepted');
    BEGIN
      PERFORM public.wf_transition_task(o,t,0,'accepted');
    EXCEPTION WHEN serialization_failure THEN stale:=true;
    END;
    PERFORM public.wf_submit_report(o,t,r,1,'Synthetic reviewed note','other',NULL);
    PERFORM set_config('request.jwt.claim.sub',outsider::text,true);
    denied:=NOT EXISTS(SELECT 1 FROM public.wf_tasks WHERE id=t);
    PERFORM set_config('request.jwt.claim.sub',m::text,true);
    PERFORM public.wf_transition_task(o,t,2,'completed');
    ok:=EXISTS(SELECT 1 FROM public.wf_tasks WHERE id=t AND status='completed' AND version=3)
      AND EXISTS(SELECT 1 FROM public.wf_reports WHERE id=r)
      AND (SELECT count(*) FROM public.wf_audit_events WHERE org_id=o)=5;
    RAISE EXCEPTION 'rollback synthetic audit' USING ERRCODE='PZ001';
  EXCEPTION WHEN SQLSTATE 'PZ001' THEN NULL;
  END;
  RESET ROLE;
  IF NOT (ok AND denied AND stale) THEN RAISE EXCEPTION 'Workflow acceptance failed'; END IF;
  IF EXISTS(SELECT 1 FROM public.wf_organizations WHERE id=o)
    OR EXISTS(SELECT 1 FROM auth.users WHERE id IN(m,a,outsider)) THEN
    RAISE EXCEPTION 'Synthetic rollback failed';
  END IF;
  RAISE NOTICE 'PASS: workflow, audit, stale-version rejection, outsider isolation, rollback';
END $audit$;
