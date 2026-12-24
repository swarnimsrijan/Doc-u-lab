import { afterEach, describe, expect, it, vi } from 'vitest'
import { CollabClient, openDocumentsUnsynced, type SocketLike } from './CollabClient'
import { FakeCollabServer } from './fakeServer'
import { MemoryOfflineStore } from './offlineStore'
import { forgetDeviceCopies, hasUnsyncedEdits } from '../auth/deviceCopies'

const clients: CollabClient[] = []

/** A socket that never connects, like a browser with no network. */
function deadSocket(): SocketLike {
  const s: SocketLike = {
    readyState: 0, onopen: null, onmessage: null, onclose: null, onerror: null,
    send() { throw new Error('not open') },
    close() {},
  }
  queueMicrotask(() => {
    s.readyState = 3
    s.onclose?.({ code: 1006, reason: '' })
  })
  return s
}

class Network {
  online = true
  constructor(private readonly server: FakeCollabServer) {}
  socket = (url: string) => (this.online ? this.server.socketFactory(url) : deadSocket())
}

function client(net: Network, user: string, store?: MemoryOfflineStore, network: EventTarget | null = null) {
  const c = new CollabClient({
    documentId: 'doc-1',
    baseUrl: 'ws://test',
    getToken: async () => user,
    user: { name: user, color: '#336699' },
    createSocket: net.socket,
    saveDelayMs: 20,
    maxSaveDelayMs: 100,
    persistDelayMs: 50,
    offline: store && { store, userId: user },
    network,
  })
  clients.push(c)
  c.connect()
  return c
}

const settle = (ms = 60) => vi.advanceTimersByTimeAsync(ms)

afterEach(() => {
  clients.splice(0).forEach((c) => c.destroy())
  vi.useRealTimers()
})

describe('CollabClient offline', () => {
  it('keeps a copy on the device and shows it before the server answers', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    await settle()
    a.text.insert(0, 'hello')
    await settle(300)
    const copy = await store.load('alice', 'doc-1')
    expect(copy).toMatchObject({ roomId: 'room-1', canEdit: true, unsynced: false })

    a.destroy()
    net.online = false
    const shown = vi.fn()
    const b = client(net, 'alice', store)
    b.on('doc', shown)
    await settle(10)
    expect(shown).toHaveBeenCalledOnce()
    expect(b.text.toString()).toBe('hello')
    expect(b.connection).not.toBe('live')
  })

  it('edits typed offline survive a closed tab and reach the server on the next visit', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('base ')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    const sync: boolean[] = []
    a.on('sync', (u) => sync.push(u))
    await settle()
    net.online = false
    server.dropAll()
    await settle(10)
    a.text.insert(a.text.length, 'typed offline')
    await settle(300)
    expect(sync).toEqual([true])
    expect(await store.load('alice', 'doc-1')).toMatchObject({ unsynced: true })
    a.destroy() // the tab is closed while still offline

    net.online = true
    const back = client(net, 'alice', store)
    const bob = client(net, 'bob')
    await settle(3000)
    expect(back.connection).toBe('live')
    expect(back.hasUnsyncedChanges()).toBe(false)
    expect(bob.text.toString()).toBe('base typed offline')
    expect(await store.load('alice', 'doc-1')).toMatchObject({ unsynced: false })
  })

  it('resends updates the server never acknowledged', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const net = new Network(server)
    const a = client(net, 'alice', new MemoryOfflineStore())
    const bob = client(net, 'bob')
    await settle()
    server.swallowUpdates = true
    a.text.insert(0, 'lost in transit')
    await settle(50)
    expect(a.hasUnsyncedChanges()).toBe(true)
    expect(openDocumentsUnsynced()).toBe(true)
    expect(bob.text.toString()).toBe('')

    server.swallowUpdates = false
    server.dropAll()
    await settle(3000)
    expect(bob.text.toString()).toBe('lost in transit')
    expect(a.hasUnsyncedChanges()).toBe(false)
    expect(openDocumentsUnsynced()).toBe(false)
  })

  it('deletes the copy when access to the document is gone', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('secret')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    await settle(300)
    a.destroy()
    expect(await store.load('alice', 'doc-1')).not.toBeNull()

    server.rejectNextAuthWith = 4403
    client(net, 'alice', store)
    await settle(5000)
    expect(await store.load('alice', 'doc-1')).toBeNull()
  })

  it('a new lineage replaces the copy instead of merging into it', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('v1')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    await settle(300)
    a.destroy()
    server.recreateRoom('v2 from a version restore')
    const b = client(net, 'alice', store)
    await settle(500)
    expect(b.text.toString()).toBe('v2 from a version restore')
    expect((await store.load('alice', 'doc-1'))?.roomId).toBe(server.roomId)
  })

  it('sign-out warns about unsynced edits and leaves nothing behind', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    await settle()
    net.online = false
    server.dropAll()
    await settle(10)
    a.text.insert(0, 'not on the server yet')
    expect(await hasUnsyncedEdits('alice', store)).toBe(true)

    await forgetDeviceCopies('alice', store)
    a.destroy() // the editor closes after sign-out and tries to write its copy
    await settle(300)
    expect(await store.load('alice', 'doc-1')).toBeNull()
    expect(await hasUnsyncedEdits('alice', store)).toBe(false)
  })

  it('keeps offline edits as a draft when the document was replaced meanwhile', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('v1')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    const a = client(net, 'alice', store)
    await settle()
    net.online = false
    server.dropAll()
    await settle(10)
    a.text.insert(a.text.length, ' + offline')
    await settle(300)
    a.destroy()

    server.recreateRoom('v0 restored') // someone restored a version while alice was away
    net.online = true
    const back = client(net, 'alice', store)
    const bob = client(net, 'bob')
    const drafts: unknown[] = []
    back.on('draft', (d) => drafts.push(d))
    await settle(3000)
    expect(back.text.toString()).toBe('v0 restored')
    expect(back.draft).toMatchObject({ text: 'v1 + offline', reason: 'replaced' })
    expect(drafts).toHaveLength(1)
    expect((await store.load('alice', 'doc-1'))?.draft).toMatchObject({ text: 'v1 + offline' })

    back.useDraft()
    await settle(300)
    expect(bob.text.toString()).toBe('v1 + offline')
    expect(back.draft).toBeNull()
    expect((await store.load('alice', 'doc-1'))?.draft).toBeNull()
  })

  it('a kept draft comes back after a reload until it is discarded', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('v1')
    const net = new Network(server)
    const store = new MemoryOfflineStore()
    await store.save('alice', 'doc-1', {
      roomId: server.roomId, state: new Uint8Array([0, 0]), lastSeq: 0, canEdit: true, unsynced: false, updatedAt: 1,
      draft: { text: 'mine', reason: 'replaced', at: 1 },
    })
    const a = client(net, 'alice', store)
    await settle(500)
    expect(a.draft?.text).toBe('mine')
    a.discardDraft()
    await settle(300)
    expect((await store.load('alice', 'doc-1'))?.draft).toBeNull()
  })

  it('keeps unsent edits as a draft when edit access was lost while offline', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('shared')
    const net = new Network(server)
    const a = client(net, 'alice', new MemoryOfflineStore())
    await settle()
    net.online = false
    server.dropAll()
    await settle(10)
    a.text.insert(0, 'unsent ')
    server.access.alice = 'READER'
    net.online = true
    await settle(3000)
    expect(a.canEdit).toBe(false)
    expect(a.text.toString()).toBe('shared')
    expect(a.draft).toMatchObject({ text: 'unsent shared', reason: 'read-only' })
    a.useDraft() // readers can't put it back
    expect(a.draft).not.toBeNull()
    expect(server.log).toHaveLength(0)
  })

  it('drops the socket as soon as the browser goes offline and reconnects when it is back', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const net = new Network(server)
    const network = new EventTarget()
    const a = client(net, 'alice', new MemoryOfflineStore(), network)
    const bob = client(net, 'bob')
    await settle()
    net.online = false
    network.dispatchEvent(new Event('offline'))
    expect(a.connection).toBe('reconnecting')
    a.text.insert(0, 'typed on the train')
    await settle(5000) // several failed retries push the backoff up
    expect(a.hasUnsyncedChanges()).toBe(true)

    net.online = true
    network.dispatchEvent(new Event('online'))
    await settle(50)
    expect(a.connection).toBe('live')
    expect(bob.text.toString()).toBe('typed on the train')
  })
})
