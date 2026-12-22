import { reactive } from 'vue'
import { notifications as api } from '../../api/client'
import type { AppNotification } from '../../api/types'

/** How often the unread count is refreshed while the tab is visible. */
export const POLL_MS = 30_000

/**
 * The signed-in user's notifications, shared by the header bell. If notification-service isn't
 * running, `available` turns false and the bell hides instead of showing errors.
 */
export const inbox = reactive({
  available: true,
  unread: 0,
  items: [] as AppNotification[],
  loading: false,
})

let timer: ReturnType<typeof setInterval> | null = null

export async function refreshCount(): Promise<void> {
  try {
    inbox.unread = await api.unreadCount()
    inbox.available = true
  } catch {
    inbox.available = false
  }
}

export async function loadLatest(): Promise<void> {
  inbox.loading = true
  try {
    inbox.items = (await api.list(0, 20)).content
    inbox.available = true
  } catch {
    inbox.available = false
  } finally {
    inbox.loading = false
  }
}

export async function markRead(n: AppNotification): Promise<void> {
  if (n.read) return
  n.read = true // optimistic; the answer has the real count
  try {
    inbox.unread = (await api.markRead(n.notificationId)).unread
  } catch {
    n.read = false
  }
}

export async function markAllRead(): Promise<void> {
  try {
    inbox.unread = (await api.markAllRead()).unread
    inbox.items.forEach((n) => (n.read = true))
  } catch {
    /* the next refresh shows the real state */
  }
}

const onVisible = () => {
  if (document.visibilityState === 'visible') void refreshCount()
}

/** Starts polling the unread count (only while the page is visible). */
export function startPolling(): void {
  stopPolling()
  void refreshCount()
  timer = setInterval(() => {
    if (document.visibilityState === 'visible') void refreshCount()
  }, POLL_MS)
  document.addEventListener('visibilitychange', onVisible)
}

/** Stops polling and forgets everything (on sign-out). */
export function stopPolling(): void {
  if (timer) clearInterval(timer)
  timer = null
  document.removeEventListener('visibilitychange', onVisible)
  inbox.unread = 0
  inbox.items = []
  inbox.available = true
}
