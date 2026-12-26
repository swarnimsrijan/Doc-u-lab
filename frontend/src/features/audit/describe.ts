import type { AuditEvent } from '../../api/types'

/** The event types the trail can be filtered by, in the order the filter lists them. */
export const AUDIT_TYPES = [
  'user.registered',
  'user.updated',
  'user.blocked',
  'user.unblocked',
  'user.role.updated',
  'document.created',
  'document.updated',
  'document.shared',
  'document.access.revoked',
  'document.deleted',
  'comment.created',
  'comment.replied',
] as const

const str = (v: unknown): string | null => (typeof v === 'string' && v ? v : null)

/**
 * One line saying what happened. `name` turns user ids into usernames (unknown ones are
 * returned shortened by the caller). Titles are as they were when the event happened.
 */
export function describeAudit(e: AuditEvent, name: (id: string) => string): string {
  const who = e.actorId ? name(e.actorId) : 'The system'
  const target = e.userId ? name(e.userId) : 'someone'
  const title = str(e.data.title)
  const doc = title ? `“${title}”` : 'a document'
  switch (e.type) {
    case 'user.registered':
      return `${who} registered as ${str(e.data.username) ?? target}`
    case 'user.updated':
      return `${who} changed their profile (now ${str(e.data.username) ?? target})`
    case 'user.blocked':
      return `${who} blocked ${target}`
    case 'user.unblocked':
      return `${who} unblocked ${target}`
    case 'user.role.updated':
      return `${who} changed ${target}'s role from ${str(e.data.oldRole) ?? '?'} to ${str(e.data.newRole) ?? '?'}`
    case 'document.created':
      return `${who} created ${doc}`
    case 'document.updated':
      return `${who} renamed a document to ${doc}`
    case 'document.shared':
      return `${who} shared ${doc} with ${target} as ${str(e.data.access) ?? 'collaborator'}`
    case 'document.access.revoked':
      return `${who} removed ${target}'s access to a document`
    case 'document.deleted':
      return `${who} deleted a document`
    case 'comment.created':
      return `${who} commented on a document`
    case 'comment.replied':
      return `${who} replied to a comment`
    default:
      return `${who}: ${e.type}`
  }
}

/** The user ids an entry mentions, so their names can be looked up in one go. */
export const userIdsOf = (events: AuditEvent[]): string[] =>
  [...new Set(events.flatMap((e) => [e.actorId, e.userId]).filter((id): id is string => !!id))]

/** A `datetime-local` value (local time, no zone) as an ISO instant, or undefined when empty. */
export function localToIso(value: string): string | undefined {
  if (!value) return undefined
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString()
}
