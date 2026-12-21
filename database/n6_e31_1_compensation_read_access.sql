-- SCRUM-638 retest: let authenticated branch members read delivery status via
-- ComplaintRepository.findTickets without exposing requests from other branches.
GRANT SELECT ON public.compensation_requests TO authenticated;
DROP POLICY IF EXISTS compensation_requests_select_branch_access ON public.compensation_requests;
CREATE POLICY compensation_requests_select_branch_access ON public.compensation_requests
  FOR SELECT TO authenticated USING (EXISTS (
    SELECT 1 FROM public.feedbacks f
    WHERE f.id = compensation_requests.feedback_id
      AND (SELECT private.has_branch_access(f.branch_id, NULL::text[]))
  ));
