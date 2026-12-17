-- Synthetic identities only. Wrap all fixture data in a rollback.
begin;
set local plpgsql.check_asserts = on;
do $tests$
declare
  org uuid:=gen_random_uuid(); other_org uuid:=gen_random_uuid();
  manager uuid:=gen_random_uuid(); agent uuid:=gen_random_uuid();
  peer uuid:=gen_random_uuid(); client uuid:=gen_random_uuid();
  disabled uuid:=gen_random_uuid(); emp uuid;
  lead uuid:=gen_random_uuid(); restricted uuid:=gen_random_uuid();
  task uuid:=gen_random_uuid(); report uuid:=gen_random_uuid();
  property uuid:=gen_random_uuid(); sid uuid:=gen_random_uuid();
  due timestamptz:=now()+interval '1 day';
begin
  insert into auth.users(id) select unnest(array[manager,agent,peer,client,disabled]);
  insert into auth.sessions(id,user_id) select id,id from auth.users;
  update auth.users set raw_app_meta_data='{"wf_must_change_password":true}' where id=manager;
  insert into public.wf_organizations(id,name) values(org,'Test Org'),(other_org,'Independent Org');
  insert into public.wf_members(org_id,user_id,role,active) values
    (org,manager,'manager',true),(org,agent,'agent',true),(org,peer,'agent',true),
    (org,client,'client',true),(org,disabled,'agent',false),(other_org,peer,'manager',true);
  insert into public.wf_leads(org_id,name,phone,source) values(other_org,'Private','+12025550101','Test');
  set local role anon;
  begin
    perform public.wf_team(org);
    raise exception 'anonymous roster access';
  exception when insufficient_privilege then null; end;
  set local role authenticated;
  perform set_config('request.jwt.claims','{}',true);
  assert not exists(select from public.wf_members);
  begin
    perform public.wf_team(org);
    raise exception 'missing subject';
  exception when insufficient_privilege then null; end;
  perform set_config('request.jwt.claims',jsonb_build_object('sub',manager,'session_id',manager)::text,true);
  assert not exists(select from public.wf_members);
  begin
    perform public.wf_create_lead(org,lead,'Lead','+12025550101','Test',true);
    raise exception 'temporary password bypass';
  exception when insufficient_privilege then null; end;
  reset role;
  update auth.users set encrypted_password='synthetic hash' where id=manager;
  assert (select raw_app_meta_data->>'wf_must_change_password'='false' from auth.users where id=manager);
  insert into auth.sessions(id,user_id,created_at) values(sid,manager,clock_timestamp()+interval '1 microsecond');
  set local role authenticated;
  assert not exists(select from public.wf_members), 'pre-change session still active';
  perform set_config('request.jwt.claims',jsonb_build_object('sub',manager,'session_id',sid)::text,true);
  assert (select count(*)=1 from public.wf_members);
  assert (select count(*)=2 from public.wf_team(org));
  assert not exists(select from public.wf_leads);
  begin
    perform public.wf_create_lead(other_org,lead,'Lead','+12025550101','Test',true);
    raise exception 'cross-tenant write';
  exception when insufficient_privilege then null; end;
  begin
    delete from public.wf_leads;
    raise exception 'direct table write';
  exception when insufficient_privilege then null; end;
  perform public.wf_create_lead(org,lead,'Lead','+12025550101','Test',true);
  begin
    perform public.wf_create_lead(org,gen_random_uuid(),'Duplicate','+12025550101','Test',true);
    raise exception 'duplicate phone';
  exception when unique_violation then null; end;
  perform public.wf_create_lead(org,restricted,'No consent','+12025550102','Test',false);
  begin
    perform public.wf_assign_task(org,restricted,task,agent,'contact',due,0);
    raise exception 'consent bypass';
  exception when raise_exception then assert sqlerrm='contact_not_permitted'; end;
  begin
    perform public.wf_assign_task(org,lead,task,disabled,'contact',due,0);
    raise exception 'inactive assignee';
  exception when raise_exception then assert sqlerrm='invalid_owner'; end;
  perform public.wf_assign_task(org,lead,task,agent,'contact',due,0);
  begin
    perform public.wf_assign_task(org,lead,gen_random_uuid(),agent,'contact',due,1);
    raise exception 'duplicate task';
  exception when unique_violation then null; end;
  perform public.wf_create_property(org,property,'Test','Test','plot',10,200.25);
  perform public.wf_create_property(org,property,'Test','Test','plot',10,200.25);
  assert (select count(*)=1 from public.wf_audit_events where action='property_created');
  begin
    perform public.wf_create_property(org,property,'Mismatch','Test','plot',10,200.25);
    raise exception 'changed retry';
  exception when unique_violation then null; end;
  foreach emp in array array[peer,client,disabled] loop
    perform set_config('request.jwt.claims',jsonb_build_object('sub',emp,'session_id',emp)::text,true);
    assert not exists(select from public.wf_leads where org_id=org);
    assert not exists(select from public.wf_tasks);
    begin
      perform public.wf_transition_task(org,task,0,'accepted');
      raise exception 'wrong task owner';
    exception when insufficient_privilege then null; end;
  end loop;
  perform set_config('request.jwt.claims',jsonb_build_object('sub',agent,'session_id',agent)::text,true);
  assert (select count(*)=1 from public.wf_leads);
  assert (select count(*)=1 from public.wf_properties);
  assert not exists(select from public.wf_audit_events);
  begin
    perform public.wf_team(org);
    raise exception 'agent saw roster';
  exception when insufficient_privilege then null; end;
  begin
    perform public.wf_advance_lead(org,lead,1,'contacted');
    raise exception 'agent stage override';
  exception when insufficient_privilege then null; end;
  begin
    perform public.wf_create_property(org,gen_random_uuid(),'Test','Area','plot',10,200);
    raise exception 'agent property write';
  exception when insufficient_privilege then null; end;
  perform public.wf_transition_task(org,task,0,'accepted');
  begin
    perform public.wf_submit_report(org,task,report,1,'Note','follow_up',now());
    raise exception 'past follow up';
  exception when raise_exception then assert sqlerrm='invalid_follow_up'; end;
  -- A stale UI cannot submit a new report after administrator reassignment.
  reset role;
  update public.wf_leads set owner_id=peer where id=lead and org_id=org;
  set local role authenticated;
  begin
    perform public.wf_submit_report(org,task,report,1,'First','connected');
    raise exception 'reassigned lead accepted';
  exception when insufficient_privilege then assert sqlerrm='lead_reassigned'; end;
  reset role;
  update public.wf_leads set owner_id=agent where id=lead and org_id=org;
  set local role authenticated;
  assert public.wf_submit_report(org,task,report,1,'First','connected')=report;
  -- Same request after lost response receives the original durable receipt.
  assert public.wf_submit_report(org,task,report,1,'First','connected')=report;
  begin
    perform public.wf_submit_report(org,task,report,1,'Changed','connected');
    raise exception 'changed retry accepted';
  exception when unique_violation then assert sqlerrm='report_request_changed'; end;
  assert (select count(*)=1 from public.wf_reports where id=report);
  assert (select version=2 from public.wf_tasks where id=task);
  reset role;
  assert (select count(*)=1 from public.wf_audit_events where entity_id=task and action='report_submitted');
  set local role authenticated;
  begin
    perform public.wf_transition_task(org,task,2,'completed');
    raise exception 'self approval';
  exception when raise_exception then assert sqlerrm='invalid_transition'; end;
  perform set_config('request.jwt.claims',jsonb_build_object('sub',manager,'session_id',sid)::text,true);
  perform public.wf_transition_task(org,task,2,'revision');
  perform set_config('request.jwt.claims',jsonb_build_object('sub',agent,'session_id',agent)::text,true);
  perform public.wf_transition_task(org,task,3,'accepted');
  perform public.wf_submit_report(org,task,gen_random_uuid(),4,'Reviewed','follow_up',due);
  perform set_config('request.jwt.claims',jsonb_build_object('sub',manager,'session_id',sid)::text,true);
  perform public.wf_transition_task(org,task,5,'completed');
  begin
    perform public.wf_transition_task(org,task,5,'completed');
    raise exception 'duplicate approval';
  exception when serialization_failure then null; end;
  assert (select count(*)=1 from public.wf_tasks where kind='follow_up' and due_at=due and owner_id=agent);
  assert (select count(*)=2 from public.wf_reports);
  assert (select count(*)=2 from public.wf_audit_events where action='report_submitted');
  begin
    perform public.wf_advance_lead(org,lead,2,'closed');
    raise exception 'unverified closing';
  exception when raise_exception then assert sqlerrm='invalid_transition'; end;
  perform public.wf_advance_lead(org,lead,2,'contacted');
  assert exists(select from public.wf_audit_events where previous_state='assigned' and next_state='contacted');
  reset role;
  delete from auth.sessions where id=sid;
  set local role authenticated;
  assert not exists(select from public.wf_reports), 'revoked session';
  reset role;
  raise notice 'PASS: auth gate, RLS, roles, consent, duplicate retries, review, scheduling, inventory, pipeline, audit';
end;
$tests$;
rollback;
