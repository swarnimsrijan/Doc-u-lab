import type { SaveState } from '../../collab/CollabClient'

/** The save line under the title. */
export function saveLabel(canEdit: boolean, save: SaveState): string {
  if (!canEdit) return 'Read only'
  switch (save.kind) {
    case 'saved':
      return 'All changes saved'
    case 'pending':
      return 'Saving…'
    case 'retrying':
      return 'Retrying save…'
    case 'rejected':
      return `Not saved: ${save.message}`
  }
}

/** Why the live session ended, from collaboration-service's close code. */
export function closedReason(code: number): string {
  if (code === 4404 || code === 4403) return 'You no longer have access to this document.'
  if (code === 4401) return 'Your session expired. Sign in again.'
  return 'The live session ended. Reload to reconnect.'
}
