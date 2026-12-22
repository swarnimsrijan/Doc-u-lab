import type { AppNotification } from '../../api/types'

/** One line saying what happened, e.g. "alice mentioned you on “Plan”". */
export function describe(n: AppNotification): string {
  const who = n.actorName ?? 'Someone'
  const what = n.documentTitle ? `“${n.documentTitle}”` : 'a document'
  switch (n.type) {
    case 'DOCUMENT_SHARED':
      return `${who} shared ${what} with you`
    case 'MENTION':
      return `${who} mentioned you on ${what}`
    case 'COMMENT_REPLY':
      return `${who} replied to your comment on ${what}`
    case 'COMMENT_ADDED':
      return `${who} commented on ${what}`
    default:
      return `${who} did something on ${what}`
  }
}

/** Where clicking it goes: the document, or the list if it has none. */
export const linkFor = (n: AppNotification): string =>
  n.documentId ? `/documents/${encodeURIComponent(n.documentId)}` : '/documents'

/** Badge text: nothing for 0, "99+" past 99. */
export const badge = (unread: number): string => (unread <= 0 ? '' : unread > 99 ? '99+' : String(unread))
