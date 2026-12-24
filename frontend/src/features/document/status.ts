import type { ConnectionState, SaveState } from '../../collab/CollabClient'

/** Whether the live session is connected and whether local edits have reached the server. */
export interface SyncStatus {
  connection: ConnectionState
  unsynced: boolean
}

/** The save line under the title. */
export function saveLabel(canEdit: boolean, save: SaveState, sync?: SyncStatus): string {
  if (sync && sync.connection !== 'live') {
    if (sync.unsynced) return sync.connection === 'closed' ? 'Not synced · edits kept on this device' : 'Offline · edits kept on this device'
    if (sync.connection === 'connecting') return 'Connecting…'
    if (sync.connection === 'reconnecting') return canEdit ? 'Offline · all changes saved' : 'Read only · offline'
  }
  if (!canEdit) return 'Read only'
  if (sync?.unsynced && save.kind === 'saved') return 'Syncing…'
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

/** Why offline edits were kept aside instead of merged. */
export function draftMessage(reason: 'replaced' | 'read-only'): string {
  return reason === 'replaced'
    ? 'This document was replaced while you were offline (for example, a version was restored), so your offline edits were not merged. Your version is kept on this device.'
    : "You can't edit this document any more, so your unsynced edits were not saved. Your version is kept on this device."
}

/** Why the live session ended, from collaboration-service's close code. */
export function closedReason(code: number): string {
  if (code === 4404 || code === 4403) return 'You no longer have access to this document.'
  if (code === 4401) return 'Your session expired. Sign in again.'
  return 'The live session ended. Reload to reconnect.'
}
