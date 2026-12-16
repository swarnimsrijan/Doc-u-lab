import { afterEach, describe, expect, it, vi } from 'vitest'
import { CollabClient, seedUpdate } from './CollabClient'
import { FakeCollabServer } from './fakeServer'
import * as Y from 'yjs'

const clients: CollabClient[] = []

function client(server: FakeCollabServer, token: string, opts: Partial<{ saveDelayMs: number }> = {}) {
  const c = new CollabClient({
    documentId: 'doc-1',
    baseUrl: 'ws://test',
    getToken: async () => token,
    user: { name: token, color: '#336699' },
    createSocket: server.socketFactory,
    saveDelayMs: opts.saveDelayMs ?? 20,
    maxSaveDelayMs: 100,
  })
  clients.push(c)
  c.connect()
  return c
}

/** Lets queued socket deliveries and timers run. */
async function settle(ms = 60) {
  await vi.advanceTimersByTimeAsync(ms)
}

afterEach(() => {
  clients.splice(0).forEach((c) => c.destroy())
  vi.useRealTimers()
})

describe('seedUpdate', () => {
  it('is identical for the same content, so two seeds merge into one copy', () => {
    const a = new Y.Doc()
    Y.applyUpdate(a, seedUpdate('hello'))
    Y.applyUpdate(a, seedUpdate('hello'))
    expect(a.getText('content').toString()).toBe('hello')
  })
})

describe('CollabClient', () => {
  it('starts from the base content and converges with concurrent edits', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('# notes\n')
    const a = client(server, 'alice')
    const b = client(server, 'bob')
    await settle()
    expect(a.text.toString()).toBe('# notes\n')
    expect(b.text.toString()).toBe('# notes\n')

    for (let i = 0; i < 10; i++) {
      a.text.insert(0, `a${i} `)
      b.text.insert(b.text.length, ` b${i}`)
    }
    await settle(200)
    expect(a.text.toString()).toBe(b.text.toString())
    for (let i = 0; i < 10; i++) {
      expect(a.text.toString()).toContain(`a${i} `)
      expect(a.text.toString()).toContain(` b${i}`)
    }
  })

  it('saves the text after edits, with a snapshot that compacts the log', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('x')
    const saves: string[] = []
    const a = client(server, 'alice')
    a.on('save', (s) => saves.push(s.kind))
    await settle()
    a.text.insert(1, 'yz')
    await settle(200)
    const last = server.saves.at(-1)
    expect(last?.text).toBe('xyz')
    expect(last?.snapshot).toBeTruthy()
    expect(server.log).toHaveLength(1)
    expect(saves).toContain('pending')
    expect(saves.at(-1)).toBe('saved')

    // A late joiner rebuilds the same text from the compacted log.
    const late = client(server, 'carol')
    await settle()
    expect(late.text.toString()).toBe('xyz')
  })

  it('readers get edits but never send updates or saves', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('read me')
    server.access.carol = 'READER'
    const a = client(server, 'alice')
    const c = client(server, 'carol')
    let canEdit: boolean | null = null
    c.on('access', (v) => (canEdit = v))
    await settle()
    expect(canEdit).toBe(false)
    c.text.insert(0, 'nope ')
    a.text.insert(0, 'yes ')
    await settle(200)
    expect(c.text.toString()).toContain('yes ')
    expect(a.text.toString()).not.toContain('nope')
    const readerSocket = [...server.sockets].find((s) => s.user === 'carol')
    expect(readerSocket?.sent.filter((m) => m.type === 'update' || m.type === 'save')).toHaveLength(0)
  })

  it('reconnects after a drop and sends edits made while offline', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const a = client(server, 'alice')
    const b = client(server, 'bob')
    const states: string[] = []
    a.on('connection', (s) => states.push(s))
    await settle()
    server.dropAll()
    await settle(10)
    a.text.insert(0, 'offline edit')
    await settle(3000)
    expect(states).toContain('reconnecting')
    expect(a.connection).toBe('live')
    expect(b.text.toString()).toBe('offline edit')
  })

  it('starts a fresh doc when the room was recreated, without duplicating text', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('v1')
    const a = client(server, 'alice')
    let docs = 0
    a.on('doc', () => docs++)
    await settle()
    expect(docs).toBe(1)
    server.recreateRoom('v1 saved')
    server.dropAll()
    await settle(3000)
    expect(docs).toBe(2)
    expect(a.text.toString()).toBe('v1 saved')
  })

  it('stops for good when access is gone', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    server.rejectNextAuthWith = 4404
    const a = client(server, 'alice')
    const closed = vi.fn()
    a.on('closed', closed)
    await settle(5000)
    expect(closed).toHaveBeenCalledWith(4404, '')
    expect(a.connection).toBe('closed')
    expect(server.sockets.size).toBe(0)
  })

  it('relays presence between clients', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    const a = client(server, 'alice')
    const b = client(server, 'bob')
    await settle()
    a.awareness.setLocalStateField('cursor', { anchor: 3 })
    await settle()
    const seen = [...b.awareness.getStates().values()].map((s) => (s.user as { name: string } | undefined)?.name)
    expect(seen).toContain('alice')
  })

  it('a newcomer sees people already present without waiting for a renewal', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('')
    client(server, 'alice')
    await settle()
    const b = client(server, 'bob')
    await settle()
    const seen = [...b.awareness.getStates().values()].map((s) => (s.user as { name: string } | undefined)?.name)
    expect(seen).toContain('alice')
  })

  it('replaceText swaps the whole text in one change that reaches others', async () => {
    vi.useFakeTimers()
    const server = new FakeCollabServer('old text')
    const a = client(server, 'alice')
    const b = client(server, 'bob')
    await settle()
    a.replaceText('restored version')
    await settle(200)
    expect(b.text.toString()).toBe('restored version')
  })
})
