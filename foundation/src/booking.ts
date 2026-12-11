import type { Actor } from './domain.ts';

export type Unit = Readonly<{ id: string; orgId: string; version: number; status: 'available' | 'reserved' }>;
export type Reservation = Readonly<{ unitId: string; orgId: string; actorId: string; requestId: string; version: number }>;
export type BookingErrorCode = 'FORBIDDEN' | 'INVALID_REQUEST' | 'CONFLICT' | 'IDEMPOTENCY_MISMATCH' | 'NOT_FOUND';
export class BookingError extends Error {
  readonly code: BookingErrorCode;
  constructor(code: BookingErrorCode) { super(code); this.code = code; }
}

/** Synthetic, process-local model. Not a persistence or distributed locking implementation. */
export class BookingLedger {
  #units = new Map<string, Unit>();
  #requests = new Map<string, { unitId: string; expectedVersion: number; result: Reservation }>();
  constructor(units: readonly Unit[]) {
    for (const unit of units) {
      const key = JSON.stringify([unit.orgId, unit.id]);
      if (this.#units.has(key) || !Number.isSafeInteger(unit.version) || unit.version < 0 ||
          !unit.id || !unit.orgId || !['available', 'reserved'].includes(unit.status)) throw new BookingError('INVALID_REQUEST');
      this.#units.set(key, Object.freeze({ ...unit }));
    }
  }
  reserve(actor: Actor, unitId: string, expectedVersion: number, requestId: string): Reservation {
    if (!actor.active || !actor.id || !actor.orgId || !['manager', 'sales'].includes(actor.role)) throw new BookingError('FORBIDDEN');
    if (!unitId || typeof requestId !== 'string' || !/^[A-Za-z0-9_-]{1,128}$/.test(requestId) ||
        !Number.isSafeInteger(expectedVersion) || expectedVersion < 0) throw new BookingError('INVALID_REQUEST');
    const key = JSON.stringify([actor.orgId, unitId]);
    const unit = this.#units.get(key);
    if (!unit) throw new BookingError('NOT_FOUND');
    const requestKey = JSON.stringify([actor.orgId, actor.id, requestId]);
    const prior = this.#requests.get(requestKey);
    if (prior) {
      if (prior.unitId !== unitId || prior.expectedVersion !== expectedVersion) throw new BookingError('IDEMPOTENCY_MISMATCH');
      return prior.result;
    }
    if (unit.status !== 'available' || unit.version !== expectedVersion || unit.version >= Number.MAX_SAFE_INTEGER) throw new BookingError('CONFLICT');
    const result = Object.freeze({ unitId, orgId: actor.orgId, actorId: actor.id, requestId, version: unit.version + 1 });
    this.#units.set(key, Object.freeze({ ...unit, status: 'reserved', version: result.version }));
    this.#requests.set(requestKey, { unitId, expectedVersion, result });
    return result;
  }
}
