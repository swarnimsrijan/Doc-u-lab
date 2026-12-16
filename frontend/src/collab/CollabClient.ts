import * as Y from 'yjs'
import { Awareness, applyAwarenessUpdate, encodeAwarenessUpdate, removeAwarenessStates } from 'y-protocols/awareness'
import { fromBase64, toBase64 } from 'lib0/buffer'

/**
 * Browser side of collaboration-service's protocol (see collaboration-service/README.md).
 *
 * The server relays opaque Yjs updates; this client seeds its Y.Doc from the room's base content,
 * replays the log, sends local updates, relays presence (awareness), and periodically saves the
 * text (with a merged snapshot that lets the server compact its log).
 */

/** Origin used for changes that came from the server, so they aren't sent back. */
const REMOTE = 'remote'
export const TEXT_NAME = 'content'
/** Close codes after which reconnecting can't help. */
const FATAL_CLOSE = new Set([4400, 4403, 4404, 4413])

export interface SocketLike {
  readyState: number
  onopen: ((ev: unknown) => void) | null
  onmessage: ((ev: { data: unknown }) => void) | null
  onclose: ((ev: { code: number; reason: string }) => void) | null
  onerror: ((ev: unknown) => void) | null
  send(data: string): void
  close(code?: number, reason?: string): void
}

export type SaveState =
  | { kind: 'saved'; revision: number | null }
  | { kind: 'pending' }
  | { kind: 'rejected'; message: string }
  | { kind: 'retrying' }

export type ConnectionState = 'connecting' | 'live' | 'reconnecting' | 'closed'

export interface CollabOptions {
  documentId: string
  /** e.g. ws://127.0.0.1:5173 */
  baseUrl: string
  /** A valid access token (refreshing if needed), or null when signed out. */
  getToken: () => Promise<string | null>
  user: { name: string; color: string }
  createSocket?: (url: string) => SocketLike
  saveDelayMs?: number
  maxSaveDelayMs?: number
  pingIntervalMs?: number
}

export interface CollabEvents {
  /** A new Y.Doc replaced the old one (first connect, or the room was recreated). Rebind editors. */
  doc: (doc: Y.Doc, text: Y.Text, awareness: Awareness) => void
  connection: (state: ConnectionState) => void
  save: (state: SaveState) => void
  access: (canEdit: boolean) => void
  notice: (message: string) => void
  /** The session ended for good (no access, document gone, signed out). */
  closed: (code: number, reason: string) => void
}

/** Builds the starting Y.Doc state for {@code content}. Identical on every client. */
export function seedUpdate(content: string): Uint8Array {
  const seed = new Y.Doc()
  seed.clientID = 0
  seed.getText(TEXT_NAME).insert(0, content)
  const update = Y.encodeStateAsUpdate(seed)
  seed.destroy()
  return update
}

export class CollabClient {
  doc: Y.Doc
  text: Y.Text
  awareness: Awareness
  canEdit = false
  connection: ConnectionState = 'connecting'

  private readonly opts: Required<Omit<CollabOptions, 'createSocket'>> & Pick<CollabOptions, 'createSocket'>
  private readonly listeners: { [K in keyof CollabEvents]: Set<CollabEvents[K]> } = {
    doc: new Set(),
    connection: new Set(),
    save: new Set(),
    access: new Set(),
    notice: new Set(),
    closed: new Set(),
  }
  private socket: SocketLike | null = null
  private roomId: string | null = null
  private lastSeq = 0
  private initialised = false
  private changedWhileOffline = false
  private compactRequested = true
  private saveTimer: ReturnType<typeof setTimeout> | null = null
  private firstUnsavedAt = 0
  private pingTimer: ReturnType<typeof setInterval> | null = null
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null
  private attempts = 0
  private destroyed = false
  private unbindDoc: () => void = () => {}

  constructor(options: CollabOptions) {
    this.opts = { saveDelayMs: 1000, maxSaveDelayMs: 5000, pingIntervalMs: 30_000, ...options }
    this.doc = new Y.Doc()
    this.text = this.doc.getText(TEXT_NAME)
    this.awareness = new Awareness(this.doc)
  }

  on<K extends keyof CollabEvents>(event: K, listener: CollabEvents[K]): () => void {
    this.listeners[event].add(listener)
    return () => this.listeners[event].delete(listener)
  }

  private emit<K extends keyof CollabEvents>(event: K, ...args: Parameters<CollabEvents[K]>): void {
    for (const l of this.listeners[event]) (l as (...a: Parameters<CollabEvents[K]>) => void)(...args)
  }

  connect(): void {
    if (this.destroyed) return
    this.setConnection(this.attempts === 0 ? 'connecting' : 'reconnecting')
    const url = `${this.opts.baseUrl}/ws/documents/${encodeURIComponent(this.opts.documentId)}`
    const socket = this.opts.createSocket ? this.opts.createSocket(url) : (new WebSocket(url) as unknown as SocketLike)
    this.socket = socket
    socket.onopen = async () => {
      const token = await this.opts.getToken()
      if (!token) {
        this.finish(4401, 'signed out')
        return
      }
      this.sendRaw({ type: 'auth', token })
    }
    socket.onmessage = (ev) => this.onMessage(String(ev.data))
    socket.onclose = (ev) => this.onClose(ev.code, ev.reason)
    socket.onerror = () => {}
  }

  /** Writes the latest text now (e.g. before leaving the page). */
  flush(): void {
    if (this.saveTimer) {
      clearTimeout(this.saveTimer)
      this.saveTimer = null
      this.save()
    }
  }

  /** Replaces the whole text in one Yjs transaction (used to restore a version). */
  replaceText(content: string): void {
    this.doc.transact(() => {
      this.text.delete(0, this.text.length)
      this.text.insert(0, content)
    })
  }

  destroy(): void {
    this.flush()
    this.destroyed = true
    this.clearTimers()
    if (this.socket) {
      this.socket.onclose = null
      this.socket.close(1000, 'bye')
    }
    this.unbindDoc()
    this.awareness.destroy()
    this.doc.destroy()
  }

  // ---- server messages ----------------------------------------------------------------------

  private onMessage(raw: string): void {
    let m: Record<string, unknown>
    try {
      m = JSON.parse(raw) as Record<string, unknown>
    } catch {
      return
    }
    switch (m.type) {
      case 'init':
        this.onInit(m)
        break
      case 'update':
        Y.applyUpdate(this.doc, fromBase64(String(m.data)), REMOTE)
        this.lastSeq = Math.max(this.lastSeq, Number(m.seq))
        if (this.canEdit) this.scheduleSave()
        break
      case 'ack':
        this.lastSeq = Math.max(this.lastSeq, Number(m.seq))
        break
      case 'awareness':
        applyAwarenessUpdate(this.awareness, fromBase64(String(m.data)), REMOTE)
        break
      case 'leave':
        removeAwarenessStates(this.awareness, [Number(m.clientId)], REMOTE)
        break
      case 'saved':
        if (!this.saveTimer) this.emit('save', { kind: 'saved', revision: Number(m.revision) })
        break
      case 'save-status':
        this.emit('save', m.status === 'rejected'
          ? { kind: 'rejected', message: String(m.message ?? 'The content was rejected.') }
          : { kind: 'retrying' })
        if (m.status !== 'rejected') this.scheduleSave()
        break
      case 'compact':
        this.compactRequested = true
        this.scheduleSave()
        break
      case 'reauth':
        void this.opts.getToken().then((token) => token && this.sendRaw({ type: 'auth', token }))
        break
      case 'access':
        this.canEdit = Boolean(m.canEdit)
        this.emit('access', this.canEdit)
        break
      case 'notice':
        this.emit('notice', String(m.message))
        break
    }
  }

  private onInit(m: Record<string, unknown>): void {
    const roomId = String(m.roomId)
    if (this.initialised && roomId !== this.roomId) {
      // The server dropped and recreated the room from the saved text; our doc was seeded from an
      // older base, so merging it would duplicate text. Start over from the server's state.
      if (this.changedWhileOffline) {
        this.emit('notice', 'You were offline too long; edits made while offline were discarded.')
      }
      this.resetDoc()
    }
    const firstForThisDoc = !this.initialised || roomId !== this.roomId
    this.roomId = roomId
    if (firstForThisDoc) {
      Y.applyUpdate(this.doc, seedUpdate(String(m.baseContent)), REMOTE)
      this.lastSeq = 0
    }
    for (const u of (m.updates as { seq: number; data: string }[]) ?? []) {
      Y.applyUpdate(this.doc, fromBase64(u.data), REMOTE)
      this.lastSeq = Math.max(this.lastSeq, u.seq)
    }
    this.lastSeq = Math.max(this.lastSeq, Number(m.seq))
    this.canEdit = Boolean(m.canEdit)
    this.emit('access', this.canEdit)

    if (!this.initialised) {
      this.bindDoc()
      this.initialised = true
      this.emit('doc', this.doc, this.text, this.awareness)
    } else if (firstForThisDoc) {
      this.bindDoc()
      this.emit('doc', this.doc, this.text, this.awareness)
    } else if (this.changedWhileOffline && this.canEdit) {
      // Same room: send everything we have; receivers ignore what they already know.
      this.sendRaw({ type: 'update', data: toBase64(Y.encodeStateAsUpdate(this.doc)) })
      this.scheduleSave()
    }
    this.changedWhileOffline = false
    this.attempts = 0
    this.setConnection('live')
    this.sendAwareness([this.doc.clientID])
    this.startPing()
  }

  private onClose(code: number, reason: string): void {
    this.socket = null
    this.clearTimers()
    if (this.destroyed) return
    if (FATAL_CLOSE.has(code) || (code === 4401 && this.attempts > 1)) {
      this.finish(code, reason)
      return
    }
    this.setConnection('reconnecting')
    const delay = Math.min(30_000, 1000 * 2 ** this.attempts)
    this.attempts++
    this.reconnectTimer = setTimeout(() => this.connect(), delay)
  }

  private finish(code: number, reason: string): void {
    this.destroyed = true
    this.clearTimers()
    this.socket?.close(1000)
    this.setConnection('closed')
    this.emit('closed', code, reason)
  }

  // ---- local changes --------------------------------------------------------------------------

  private bindDoc(): void {
    this.unbindDoc()
    const onUpdate = (update: Uint8Array, origin: unknown) => {
      if (origin === REMOTE || !this.canEdit) return
      if (this.isLive()) {
        this.sendRaw({ type: 'update', data: toBase64(update) })
      } else {
        this.changedWhileOffline = true
      }
      this.scheduleSave()
    }
    const onAwareness = (
      { added, updated, removed }: { added: number[]; updated: number[]; removed: number[] },
      origin: unknown,
    ) => {
      if (origin === REMOTE) {
        // Someone new appeared: tell them about us now rather than at the next 15 s renewal.
        if (added.some((id) => id !== this.doc.clientID)) this.sendAwareness([this.doc.clientID])
        return
      }
      this.sendAwareness(added.concat(updated, removed))
    }
    this.doc.on('update', onUpdate)
    this.awareness.on('update', onAwareness)
    this.awareness.setLocalStateField('user', this.opts.user)
    this.unbindDoc = () => {
      this.doc.off('update', onUpdate)
      this.awareness.off('update', onAwareness)
    }
  }

  private resetDoc(): void {
    this.unbindDoc()
    this.awareness.destroy()
    this.doc.destroy()
    this.doc = new Y.Doc()
    this.text = this.doc.getText(TEXT_NAME)
    this.awareness = new Awareness(this.doc)
    this.compactRequested = true
  }

  private sendAwareness(clients: number[]): void {
    if (!this.isLive() || clients.length === 0) return
    this.sendRaw({
      type: 'awareness',
      clientId: this.doc.clientID,
      data: toBase64(encodeAwarenessUpdate(this.awareness, clients)),
    })
  }

  private scheduleSave(): void {
    if (!this.canEdit) return
    const now = Date.now()
    if (!this.saveTimer) this.firstUnsavedAt = now
    this.emit('save', { kind: 'pending' })
    if (this.saveTimer) clearTimeout(this.saveTimer)
    const wait = Math.max(0, Math.min(this.opts.saveDelayMs, this.firstUnsavedAt + this.opts.maxSaveDelayMs - now))
    this.saveTimer = setTimeout(() => {
      this.saveTimer = null
      this.save()
    }, wait)
  }

  private save(): void {
    if (!this.isLive() || !this.canEdit) {
      if (this.canEdit) this.changedWhileOffline = true
      return
    }
    const message: Record<string, unknown> = { type: 'save', text: this.text.toString(), upToSeq: this.lastSeq }
    if (this.compactRequested && this.lastSeq > 0) {
      message.snapshot = toBase64(Y.encodeStateAsUpdate(this.doc))
      this.compactRequested = false
    }
    this.sendRaw(message)
  }

  // ---- plumbing -------------------------------------------------------------------------------

  private isLive(): boolean {
    return this.connection === 'live' && this.socket?.readyState === 1
  }

  private sendRaw(message: Record<string, unknown>): void {
    if (this.socket?.readyState === 1) this.socket.send(JSON.stringify(message))
  }

  private setConnection(state: ConnectionState): void {
    this.connection = state
    this.emit('connection', state)
  }

  private startPing(): void {
    if (this.pingTimer) clearInterval(this.pingTimer)
    this.pingTimer = setInterval(() => this.sendRaw({ type: 'ping' }), this.opts.pingIntervalMs)
  }

  private clearTimers(): void {
    if (this.pingTimer) clearInterval(this.pingTimer)
    if (this.reconnectTimer) clearTimeout(this.reconnectTimer)
    this.pingTimer = null
    this.reconnectTimer = null
  }
}
