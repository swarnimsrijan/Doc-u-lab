import { describe, expect, it } from 'vitest'
import type { AuditEvent } from '../../api/types'
import { AUDIT_TYPES, describeAudit, localToIso, userIdsOf } from './describe'

const names: Record<string, string> = { a: 'root', b: 'bob' }
const name = (id: string) => names[id] ?? id.slice(0, 8)

function event(type: string, data: Record<string, unknown> = {}, actorId: string | null = 'a', userId: string | null = 'b'): AuditEvent {
  return { eventId: 'e', type, version: 1, occurredAt: '2026-12-25T10:00:00Z', recordedAt: '2026-12-25T10:00:01Z',
    actorId, documentId: null, userId, data }
}

describe('describeAudit', () => {
  it('names the admin and the target of admin actions', () => {
    expect(describeAudit(event('user.blocked'), name)).toBe('root blocked bob')
    expect(describeAudit(event('user.unblocked'), name)).toBe('root unblocked bob')
    expect(describeAudit(event('user.role.updated', { oldRole: 'USER', newRole: 'ADMIN' }), name))
      .toBe("root changed bob's role from USER to ADMIN")
  })

  it('uses the title the event carried', () => {
    expect(describeAudit(event('document.shared', { title: 'Plan', access: 'EDITOR' }), name))
      .toBe('root shared “Plan” with bob as EDITOR')
    expect(describeAudit(event('document.created', {}, 'a', null), name)).toBe('root created a document')
  })

  it('handles system events and unknown types', () => {
    expect(describeAudit(event('document.deleted', {}, null, null), name)).toBe('The system deleted a document')
    expect(describeAudit(event('future.thing'), name)).toBe('root: future.thing')
  })

  it('has a line for every filterable type', () => {
    for (const type of AUDIT_TYPES) {
      expect(describeAudit(event(type), name)).not.toContain(type)
    }
  })
})

describe('helpers', () => {
  it('collects distinct user ids', () => {
    expect(userIdsOf([event('user.blocked'), event('document.deleted', {}, 'a', null)])).toEqual(['a', 'b'])
  })

  it('turns local date-times into instants and ignores junk', () => {
    expect(localToIso('')).toBeUndefined()
    expect(localToIso('nonsense')).toBeUndefined()
    expect(localToIso('2026-12-25T10:30')).toBe(new Date('2026-12-25T10:30').toISOString())
  })
})
