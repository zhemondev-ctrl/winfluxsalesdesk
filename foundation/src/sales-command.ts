import type { Actor, Lead } from './domain.ts';

export type TaskKind = 'contact' | 'follow_up' | 'visit' | 'proposal' | 'training' | 'sale_review';
export type TaskStatus = 'assigned' | 'accepted' | 'submitted' | 'completed' | 'revision';
export type Task = Readonly<{ id: string; orgId: string; leadId: string; ownerId: string; assignedBy: string; kind: TaskKind; dueAt: number; status: TaskStatus; version: number; evidenceRef?: string }>;
export type AuditEvent = Readonly<{ seq: number; orgId: string; actorId: string; taskId: string; action: string; at: number; version: number }>;
export type DueNotice = Readonly<{ taskId: string; ownerId: string; kind: 'due_soon' | 'overdue'; dueAt: number }>;
export type SaleProof = Readonly<{ orgId: string; leadId: string; bookingRef: string; receiptRef: string; verified: boolean }>;
export class CommandError extends Error {
  readonly code: 'FORBIDDEN' | 'INVALID' | 'CONFLICT' | 'NOT_FOUND' | 'EVIDENCE_REQUIRED';
  constructor(code: CommandError['code']) { super(code); this.code = code; }
}
const validId = (s: unknown): s is string => typeof s === 'string' && /^[A-Za-z0-9_-]{1,128}$/.test(s);
const kinds: readonly TaskKind[] = ['contact','follow_up','visit','proposal','training','sale_review'];
const key = (org: string, id: string) => JSON.stringify([org,id]);
const validTime = (n: number) => Number.isSafeInteger(n) && n >= 0;

/** Process-local synthetic workflow. Actor identity and sale proof must come from a trusted server adapter in production. */
export class SalesCommandLedger {
  #members = new Map<string, Actor>();
  #leads = new Map<string, Lead>();
  #tasks = new Map<string, Task>();
  #audit: AuditEvent[] = [];
  #clock: () => number;
  #sales = new Map<string, Readonly<SaleProof>>();
  constructor(members: readonly Actor[], leads: readonly Lead[], clock: () => number = Date.now) {
    this.#clock = clock;
    for (const m of members) {
      if (!validId(m.id) || !validId(m.orgId) || !['manager','sales'].includes(m.role) || this.#members.has(key(m.orgId,m.id))) throw new CommandError('INVALID');
      this.#members.set(key(m.orgId,m.id), Object.freeze({...m}));
    }
    for (const l of leads) {
      if (!validId(l.id) || !validId(l.orgId) || this.#leads.has(key(l.orgId,l.id)) || !Number.isSafeInteger(l.version) || l.version < 0) throw new CommandError('INVALID');
      this.#leads.set(key(l.orgId,l.id), Object.freeze({...l}));
    }
  }
  #actor(actor: Actor, manager = false): Actor {
    const m = this.#members.get(key(actor.orgId,actor.id));
    if (!m?.active || !actor.active || m.role !== actor.role || (manager && m.role !== 'manager')) throw new CommandError('FORBIDDEN');
    return m;
  }
  #now(): number { const n = this.#clock(); if (!validTime(n)) throw new CommandError('INVALID'); return n; }
  #log(actor: Actor, taskId: string, action: string, version: number, at: number) {
    this.#audit.push(Object.freeze({seq:this.#audit.length+1,orgId:actor.orgId,actorId:actor.id,taskId,action,at,version}));
  }
  assignLead(actor: Actor, leadId: string, ownerId: string, expectedVersion: number): Lead {
    const m = this.#actor(actor,true), k = key(m.orgId,leadId);
    const lead = this.#leads.get(k), owner = this.#members.get(key(m.orgId,ownerId));
    if (!lead) throw new CommandError('NOT_FOUND');
    if (!owner?.active || owner.role !== 'sales') throw new CommandError('FORBIDDEN');
    if (lead.version !== expectedVersion || lead.version >= Number.MAX_SAFE_INTEGER || !['new','assigned','contacted','qualified'].includes(lead.stage) || this.#sales.has(k)) throw new CommandError('CONFLICT');
    if (lead.ownerId === ownerId && lead.stage !== 'new') return lead;
    if ([...this.#tasks.values()].some(t=>t.orgId===m.orgId && t.leadId===leadId && t.status!=='completed')) throw new CommandError('CONFLICT');
    const at = this.#now();
    const next: Lead = Object.freeze({...lead,ownerId,stage:lead.stage==='new'?'assigned':lead.stage,version:lead.version+1});
    this.#leads.set(k,next); this.#log(m,leadId,'lead_assigned',next.version,at); return next;
  }
  assignTask(actor: Actor, input: {id:string;leadId:string;ownerId:string;kind:TaskKind;dueAt:number}): Task {
    const m = this.#actor(actor,true), at = this.#now();
    if (!validId(input.id) || !validId(input.leadId) || !validId(input.ownerId) || !kinds.includes(input.kind) || !validTime(input.dueAt) || input.dueAt <= at) throw new CommandError('INVALID');
    const lead = this.#leads.get(key(m.orgId,input.leadId)), owner = this.#members.get(key(m.orgId,input.ownerId));
    if (!lead) throw new CommandError('NOT_FOUND');
    if (!owner?.active || owner.role !== 'sales' || lead.ownerId !== owner.id) throw new CommandError('FORBIDDEN');
    const k = key(m.orgId,input.id);
    if (this.#tasks.has(k) || lead.stage==='new' || lead.stage==='lost' || this.#sales.has(key(m.orgId,lead.id))) throw new CommandError('CONFLICT');
    const t: Task = Object.freeze({...input,orgId:m.orgId,assignedBy:m.id,status:'assigned',version:0});
    this.#tasks.set(k,t); this.#log(m,t.id,'task_assigned',t.version,at); return t;
  }
  transition(actor: Actor, taskId: string, expectedVersion: number, action: 'accept'|'submit'|'approve'|'revise', evidenceRef?: string): Task {
    const m = this.#actor(actor), k = key(m.orgId,taskId), task = this.#tasks.get(k);
    if (!task) throw new CommandError('NOT_FOUND');
    const review = action==='approve'||action==='revise';
    if (review ? m.role!=='manager' : m.role!=='sales'||m.id!==task.ownerId) throw new CommandError('FORBIDDEN');
    if (task.version!==expectedVersion || task.version>=Number.MAX_SAFE_INTEGER) throw new CommandError('CONFLICT');
    const status: TaskStatus | undefined = action==='accept' && ['assigned','revision'].includes(task.status) ? 'accepted' : action==='submit' && task.status==='accepted' ? 'submitted' : action==='approve' && task.status==='submitted' ? 'completed' : action==='revise' && task.status==='submitted' ? 'revision' : undefined;
    if (!status) throw new CommandError('CONFLICT');
    if (action==='submit' && !validId(evidenceRef)) throw new CommandError('EVIDENCE_REQUIRED');
    const at = this.#now();
    const next: Task = Object.freeze({...task,status,version:task.version+1,evidenceRef:action==='submit'?evidenceRef:action==='revise'?undefined:task.evidenceRef});
    this.#tasks.set(k,next); this.#log(m,taskId,action,next.version,at); return next;
  }
  tasks(actor: Actor): readonly Task[] {
    const m = this.#actor(actor);
    return [...this.#tasks.values()].filter(t=>t.orgId===m.orgId && (m.role==='manager'||t.ownerId===m.id));
  }
  audit(actor: Actor): readonly AuditEvent[] {
    const m = this.#actor(actor,true); return this.#audit.filter(e=>e.orgId===m.orgId);
  }
  /** Pure notice preview. A durable outbox and scheduler are required for delivery. */
  notices(actor: Actor, windowMs = 3600000): readonly DueNotice[] {
    const m = this.#actor(actor,true), now = this.#now();
    if (!Number.isSafeInteger(windowMs)||windowMs<0||windowMs>86400000) throw new CommandError('INVALID');
    return this.tasks(m).filter(t=>['assigned','accepted','revision'].includes(t.status)&&t.dueAt-now<=windowMs).map(t=>Object.freeze({taskId:t.id,ownerId:t.ownerId,kind:t.dueAt<=now?'overdue':'due_soon',dueAt:t.dueAt}));
  }
  /** Synthetic verification gate, never treats an AI recommendation as proof. */
  confirmSale(actor: Actor, taskId: string, proof: SaleProof): Readonly<SaleProof> {
    const m = this.#actor(actor,true), task = this.#tasks.get(key(m.orgId,taskId));
    if (!task) throw new CommandError('NOT_FOUND');
    if (task.kind!=='sale_review'||task.status!=='completed'||proof.orgId!==m.orgId||proof.leadId!==task.leadId||proof.verified!==true||!validId(proof.bookingRef)||!validId(proof.receiptRef)) throw new CommandError('EVIDENCE_REQUIRED');
    const k = key(m.orgId,task.leadId), lead = this.#leads.get(k), prior = this.#sales.get(k);
    if (lead?.stage!=='qualified') throw new CommandError('CONFLICT');
    if (prior) { if (prior.bookingRef===proof.bookingRef&&prior.receiptRef===proof.receiptRef) return prior; throw new CommandError('CONFLICT'); }
    if ([...this.#sales.values()].some(p=>p.orgId===m.orgId&&(p.bookingRef===proof.bookingRef||p.receiptRef===proof.receiptRef))) throw new CommandError('CONFLICT');
    const at = this.#now(), result = Object.freeze({...proof});
    this.#sales.set(k,result); this.#log(m,taskId,'sale_confirmed',task.version,at); return result;
  }
  summary(actor: Actor) {
    const m = this.#actor(actor), tasks = this.tasks(m);
    return {assigned:tasks.length,open:tasks.filter(t=>t.status!=='completed').length,review:tasks.filter(t=>t.status==='submitted').length,completed:tasks.filter(t=>t.status==='completed').length,confirmedSales:[...this.#sales.values()].filter(p=>p.orgId===m.orgId&&(m.role==='manager'||this.#leads.get(key(m.orgId,p.leadId))?.ownerId===m.id)).length};
  }
}
