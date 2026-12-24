import type { SocketLike } from './CollabClient'

/**
 * In-memory stand-in for collaboration-service, implementing the same relay protocol, for unit
 * tests. Delivery is asynchronous (queueMicrotask) like a real socket.
 */
export class FakeCollabServer {
  roomId = 'room-1'
  baseContent: string
  log: { seq: number; data: string }[] = []
  seq = 0
  saves: { text: string; upToSeq: number; snapshot?: string; user: string }[] = []
  sockets = new Set<FakeSocket>()
  access: Record<string, 'EDITOR' | 'READER'> = {}
  /** When true, updates are dropped without storing or acking them (a connection dying mid-send). */
  swallowUpdates = false
  /** Close code for the next auth (e.g. 4404). */
  rejectNextAuthWith: number | null = null

  constructor(baseContent: string) {
    this.baseContent = baseContent
  }

  socketFactory = (url: string): SocketLike => {
    const socket = new FakeSocket(this, url)
    this.sockets.add(socket)
    return socket
  }

  /** Drops the room like an idle eviction: next joiners get a new room seeded from {@code content}. */
  recreateRoom(content: string): void {
    this.roomId = 'room-' + Math.random().toString(36).slice(2)
    this.baseContent = content
    this.log = []
    this.seq = 0
  }

  /** Simulates a network drop for every open socket. */
  dropAll(code = 1006): void {
    for (const s of [...this.sockets]) s.serverClose(code)
  }

  handle(socket: FakeSocket, raw: string): void {
    const m = JSON.parse(raw) as Record<string, unknown>
    if (!socket.user) {
      if (m.type !== 'auth') return socket.serverClose(4401)
      if (this.rejectNextAuthWith) {
        const code = this.rejectNextAuthWith
        this.rejectNextAuthWith = null
        return socket.serverClose(code)
      }
      socket.user = String(m.token)
      socket.role = this.access[socket.user] ?? 'EDITOR'
      return socket.deliver({
        type: 'init', roomId: this.roomId, baseContent: this.baseContent, seq: this.seq,
        canEdit: socket.role === 'EDITOR', updates: [...this.log], user: { username: socket.user },
      })
    }
    const others = [...this.sockets].filter((s) => s !== socket && s.user)
    switch (m.type) {
      case 'update': {
        if (socket.role !== 'EDITOR') return socket.deliver({ type: 'error', code: 'READ_ONLY' })
        if (this.swallowUpdates) return
        const seq = ++this.seq
        this.log.push({ seq, data: String(m.data) })
        others.forEach((s) => s.deliver({ type: 'update', seq, data: m.data }))
        return socket.deliver({ type: 'ack', seq })
      }
      case 'awareness':
        others.forEach((s) => s.deliver({ type: 'awareness', data: m.data }))
        return
      case 'save': {
        if (socket.role !== 'EDITOR') return socket.deliver({ type: 'error', code: 'READ_ONLY' })
        const upToSeq = Number(m.upToSeq)
        if (m.snapshot) {
          this.log = this.log.filter((e) => e.seq > upToSeq)
          this.log.unshift({ seq: upToSeq, data: String(m.snapshot) })
        }
        this.saves.push({ text: String(m.text), upToSeq, snapshot: m.snapshot as string | undefined, user: socket.user })
        ;[socket, ...others].forEach((s) => s.deliver({ type: 'saved', revision: this.saves.length, seq: upToSeq }))
        return
      }
    }
  }
}

export class FakeSocket implements SocketLike {
  readyState = 0
  onopen: ((ev: unknown) => void) | null = null
  onmessage: ((ev: { data: unknown }) => void) | null = null
  onclose: ((ev: { code: number; reason: string }) => void) | null = null
  onerror: ((ev: unknown) => void) | null = null
  user: string | null = null
  role: 'EDITOR' | 'READER' = 'EDITOR'
  sent: Record<string, unknown>[] = []

  constructor(
    private readonly server: FakeCollabServer,
    readonly url: string,
  ) {
    queueMicrotask(() => {
      this.readyState = 1
      this.onopen?.({})
    })
  }

  send(data: string): void {
    if (this.readyState !== 1) throw new Error('not open')
    this.sent.push(JSON.parse(data) as Record<string, unknown>)
    queueMicrotask(() => this.server.handle(this, data))
  }

  deliver(message: Record<string, unknown>): void {
    queueMicrotask(() => {
      if (this.readyState === 1) this.onmessage?.({ data: JSON.stringify(message) })
    })
  }

  serverClose(code: number): void {
    if (this.readyState === 3) return
    this.readyState = 3
    this.server.sockets.delete(this)
    queueMicrotask(() => this.onclose?.({ code, reason: '' }))
  }

  close(code = 1000): void {
    this.serverClose(code)
  }
}
