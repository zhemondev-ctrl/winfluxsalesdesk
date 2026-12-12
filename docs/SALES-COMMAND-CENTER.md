# WinFlux Sales Command Center

Status: synthetic process-local foundation only; not live CRM. Manager assignment and work review, explicit agent submitted evidence, training task lifecycle, due notice preview and verified sale confirmation gate. Audit records only CRM actions. No monitoring of personal phone use, covert audio, location or automated disciplinary decisions.

## Production adapter requirements
Authenticate server-side, authorize organization/role and active membership from trusted storage. Use Postgres transactions, optimistic versions, RLS, unique request keys, append-only audit events and a durable outbox; separate audit read role. Verify booking and receipt against authoritative records, never accept a client-supplied verified flag. Explicitly review AI summaries and corrections. Enforce contact preferences and working hours. No external messages or financial decisions triggered without approved policy. 
Training: product knowledge, consent, qualification, objection handling, follow-up, evidence and quality review. Manager assigns practice task; agent submits evidence; manager approves or requests correction. 
Automation: generate reminder on due window, overdue queue on expiry, review task on submission. No automated employee punishment; human review. Confirmed sales counted only after validated booking/receipt and manager approval. 
UI proposal: Control board (unassigned leads, active task queue, review queue, confirmed deals); assignment drawer (eligible agent, due, task type); agent workspace (my tasks, timeline, reviewed notes); training center; audit explorer; sale verification; automation controls. 
FigJam workflow: https://www.figma.com/board/W9cWb7NrPuZVoYVARJSzme
SOP: https://docs.google.com/document/d/1xX1esfdoO_eOILscSXf-sY0Dp8zTu6GZPXFujkBeBOA/edit
