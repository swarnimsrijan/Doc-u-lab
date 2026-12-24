import { openDocumentsUnsynced } from '../collab/CollabClient'
import { offlineStore, type OfflineStore } from '../collab/offlineStore'

/**
 * Document copies kept on this device (see collab/offlineStore.ts) follow the account: they're
 * deleted on sign-out, and signing in deletes copies left by anyone else.
 */

/** Call right after signing in. */
export async function claimDeviceCopies(userId: string, store: OfflineStore = offlineStore): Promise<void> {
  await store.activate(userId).catch(() => {})
}

/** True if signing out now would delete edits the server doesn't have yet. */
export async function hasUnsyncedEdits(userId: string, store: OfflineStore = offlineStore): Promise<boolean> {
  if (openDocumentsUnsynced()) return true
  return store.hasUnsynced(userId).catch(() => false)
}

/** Call when signing out, before the open document closes. */
export async function forgetDeviceCopies(userId: string, store: OfflineStore = offlineStore): Promise<void> {
  await store.forgetUser(userId).catch(() => {})
}
