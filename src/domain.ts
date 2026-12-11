export type Stage = 'new' | 'assigned' | 'contacted' | 'qualified' | 'lost';
export type Role = 'manager' | 'sales';
export type Actor = Readonly<{ id: string; orgId: string; role: Role; active: boolean }>;
export type Lead = Readonly<{ id: string; orgId: string; ownerId: string; name: string; stage: Stage; version: number }>;
export class DomainError extends Error {
  readonly code: 'FORBIDDEN' | 'CONFLICT' | 'INVALID_TRANSITION';
  constructor(code: DomainError['code']) { super(code); this.code = code; }
}
const transitions: Readonly<Record<Stage, readonly Stage[]>> = {
  new: ['assigned', 'lost'], assigned: ['contacted', 'lost'],
  contacted: ['qualified', 'lost'], qualified: ['lost'], lost: [],
};
export function canAccess(actor: Actor, lead: Lead): boolean {
  return actor.active === true && actor.orgId === lead.orgId &&
    (actor.role === 'manager' || (actor.role === 'sales' && actor.id === lead.ownerId));
}
export function advanceLead(actor: Actor, lead: Lead, next: Stage, expectedVersion: number): Lead {
  if (!canAccess(actor, lead)) throw new DomainError('FORBIDDEN');
  if (lead.version !== expectedVersion) throw new DomainError('CONFLICT');
  if (!transitions[lead.stage]?.includes(next)) throw new DomainError('INVALID_TRANSITION');
  return { ...lead, stage: next, version: lead.version + 1 };
}
export function summarize(actor: Actor, leads: readonly Lead[]) {
  const visible = leads.filter(lead => canAccess(actor, lead));
  return { total: visible.length, qualified: visible.filter(l => l.stage === 'qualified').length,
    lost: visible.filter(l => l.stage === 'lost').length };
}
