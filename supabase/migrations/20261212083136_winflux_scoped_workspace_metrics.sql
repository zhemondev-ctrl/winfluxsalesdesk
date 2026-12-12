CREATE FUNCTION public.wf_workspace_metrics(p_org uuid)
RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path = ''
AS $$
DECLARE result jsonb;
BEGIN
  IF (SELECT auth.uid()) IS NULL OR NOT EXISTS (
    SELECT 1 FROM public.wf_members m WHERE m.org_id=p_org
      AND m.user_id=(SELECT auth.uid()) AND m.active AND m.role IN ('manager','agent')
  ) THEN
    RAISE EXCEPTION 'Workspace access denied' USING ERRCODE='42501';
  END IF;
  SELECT jsonb_build_object(
    'visible_leads', (SELECT count(*) FROM public.wf_leads l WHERE l.org_id=p_org),
    'open_tasks', count(*) FILTER (WHERE t.status IN ('assigned','accepted','revision','submitted')),
    'overdue_tasks', count(*) FILTER (WHERE t.status IN ('assigned','accepted','revision') AND t.due_at < now()),
    'due_24h', count(*) FILTER (WHERE t.status IN ('assigned','accepted','revision') AND t.due_at >= now() AND t.due_at <= now()+interval '24 hours'),
    'awaiting_review', count(*) FILTER (WHERE t.status='submitted'),
    'completed_tasks', count(*) FILTER (WHERE t.status='completed'),
    'as_of', now()
  ) INTO result FROM public.wf_tasks t WHERE t.org_id=p_org;
  RETURN result;
END;
$$;
REVOKE ALL ON FUNCTION public.wf_workspace_metrics(uuid) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.wf_workspace_metrics(uuid) TO authenticated;
