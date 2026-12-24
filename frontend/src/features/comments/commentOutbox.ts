import { reactive } from 'vue'
import { comments } from '../../api/client'
import { ApiError } from '../../api/http'
import type { CommentType } from '../../api/types'

/**
 * Comments and replies written without a network wait here (in localStorage, per user) and are
 * posted when the connection is back. Each carries a client-generated Idempotency-Key, so a
 * request that reached comment-service but whose answer was lost doesn't post twice.
 */
export interface QueuedComment {
  key: string
  userId: string
  documentId: string
  /** Null for a top-level comment. */
  parentId: string | null
  text: string
  type: CommentType | null
  queuedAt: number
  /** Set when comment-service refused it (e.g. access lost); it stays until discarded. */
  error?: string
}

export interface OutboxStorage {
  read(): QueuedComment[]
  write(items: QueuedComment[]): void
}

export type Sender = (item: QueuedComment) => Promise<unknown>

const STORAGE_KEY = 'doculab.commentOutbox'

export const localOutboxStorage: OutboxStorage = {
  read() {
    try {
      return JSON.parse(localStorage.getItem(STORAGE_KEY) ?? '[]') as QueuedComment[]
    } catch {
      return []
    }
  },
  write(items) {
    if (items.length) localStorage.setItem(STORAGE_KEY, JSON.stringify(items))
    else localStorage.removeItem(STORAGE_KEY)
  },
}

export function memoryOutboxStorage(): OutboxStorage {
  let items: QueuedComment[] = []
  return { read: () => items.map((i) => ({ ...i })), write: (next) => (items = next.map((i) => ({ ...i }))) }
}

/** No answer at all (offline, server unreachable), as opposed to comment-service saying no. */
export function isNetworkError(e: unknown): boolean {
  return !(e instanceof ApiError) || e.status === 502 || e.status === 503 || e.status === 504
}

/** 409 is two identical requests racing on the idempotency key; the retry replays. */
const retryable = (e: unknown) => isNetworkError(e) || (e instanceof ApiError && e.status === 409)

export const sendQueued: Sender = (item) =>
  item.parentId
    ? comments.reply(item.documentId, item.parentId, item.text, item.key)
    : comments.add(item.documentId, item.text, item.type ?? 'SUGGESTION', item.key)

export type SubmitResult = { status: 'sent' } | { status: 'queued' } | { status: 'refused'; error: unknown }

export class CommentOutbox {
  /** Reactive copy for the UI. */
  readonly items: QueuedComment[] = reactive([])
  private flushing: Promise<number> | null = null

  constructor(
    private readonly storage: OutboxStorage = localOutboxStorage,
    private readonly send: Sender = sendQueued,
    private readonly newKey: () => string = () => crypto.randomUUID(),
  ) {
    this.items.push(...storage.read())
  }

  /** Queues {@code draft} and tries to post it at once. */
  async submit(draft: Omit<QueuedComment, 'key' | 'queuedAt' | 'error'>): Promise<SubmitResult> {
    const item: QueuedComment = { ...draft, key: this.newKey(), queuedAt: Date.now() }
    this.save([...this.items, item])
    try {
      await this.send(item)
      this.drop(item.key)
      return { status: 'sent' }
    } catch (e) {
      if (retryable(e)) return { status: 'queued' }
      // Refused right away (validation, no access): the user still has the text in the form.
      this.drop(item.key)
      return { status: 'refused', error: e }
    }
  }

  /** Posts the user's queued items in order. Resolves to how many were sent. */
  flush(userId: string): Promise<number> {
    this.flushing ??= this.flushNow(userId).finally(() => (this.flushing = null))
    return this.flushing
  }

  private async flushNow(userId: string): Promise<number> {
    let sent = 0
    for (const item of this.items.filter((i) => i.userId === userId && !i.error)) {
      try {
        await this.send(item)
        this.drop(item.key)
        sent++
      } catch (e) {
        if (retryable(e)) break // still offline; keep the rest in order
        this.save(this.items.map((i) => (i.key === item.key ? { ...i, error: e instanceof Error ? e.message : 'Refused.' } : i)))
      }
    }
    return sent
  }

  pending(userId: string, documentId: string): QueuedComment[] {
    return this.items.filter((i) => i.userId === userId && i.documentId === documentId)
  }

  hasPending(userId: string): boolean {
    return this.items.some((i) => i.userId === userId)
  }

  discard(key: string): void {
    this.drop(key)
  }

  forgetUser(userId: string): void {
    this.save(this.items.filter((i) => i.userId !== userId))
  }

  /** Keeps only {@code userId}'s items (someone else signed in on this device). */
  keepOnly(userId: string): void {
    this.save(this.items.filter((i) => i.userId === userId))
  }

  private drop(key: string): void {
    this.save(this.items.filter((i) => i.key !== key))
  }

  private save(next: QueuedComment[]): void {
    this.items.splice(0, this.items.length, ...next)
    this.storage.write(next)
  }
}

export const commentOutbox = new CommentOutbox()

/** Posts queued comments whenever the browser comes back online and every 30 s while any wait. */
export function autoFlushComments(currentUserId: () => string | null, outbox = commentOutbox): () => void {
  const flush = () => {
    const userId = currentUserId()
    if (userId && outbox.hasPending(userId)) void outbox.flush(userId)
  }
  window.addEventListener('online', flush)
  const timer = setInterval(flush, 30_000)
  flush()
  return () => {
    window.removeEventListener('online', flush)
    clearInterval(timer)
  }
}
