import { openDocumentsUnsynced } from '../collab/CollabClient'
import { offlineStore, type OfflineStore } from '../collab/offlineStore'
import { commentOutbox, type CommentOutbox } from '../features/comments/commentOutbox'

/**
 * What's kept on this device for offline use (document copies, see collab/offlineStore.ts, and
 * queued comments, see features/comments/commentOutbox.ts) follows the account: it's deleted on
 * sign-out, and signing in deletes whatever anyone else left behind.
 */

/** Call right after signing in. */
export async function claimDeviceCopies(userId: string, store: OfflineStore = offlineStore,
                                        outbox: CommentOutbox = commentOutbox): Promise<void> {
  outbox.keepOnly(userId)
  await store.activate(userId).catch(() => {})
}

/** True if signing out now would delete edits or comments the server doesn't have yet. */
export async function hasUnsyncedEdits(userId: string, store: OfflineStore = offlineStore,
                                       outbox: CommentOutbox = commentOutbox): Promise<boolean> {
  if (openDocumentsUnsynced() || outbox.hasPending(userId)) return true
  return store.hasUnsynced(userId).catch(() => false)
}

/** Call when signing out, before the open document closes. */
export async function forgetDeviceCopies(userId: string, store: OfflineStore = offlineStore,
                                         outbox: CommentOutbox = commentOutbox): Promise<void> {
  outbox.forgetUser(userId)
  await store.forgetUser(userId).catch(() => {})
}
