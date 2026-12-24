import { describe, expect, it } from 'vitest'
import { IDBFactory } from 'fake-indexeddb'
import { IndexedDbOfflineStore, MemoryOfflineStore, type OfflineCopy, type OfflineStore } from './offlineStore'

const copy = (over: Partial<OfflineCopy> = {}): OfflineCopy => ({
  roomId: 'room-1', state: new Uint8Array([1, 2, 3]), lastSeq: 4, canEdit: true, unsynced: false, updatedAt: 1, ...over,
})

const stores: [string, () => OfflineStore][] = [
  ['memory', () => new MemoryOfflineStore()],
  ['IndexedDB', () => new IndexedDbOfflineStore(new IDBFactory())],
]

describe.each(stores)('%s offline store', (_name, create) => {
  it('keeps a copy per user and document', async () => {
    const store = create()
    await store.save('alice', 'doc-1', copy())
    await store.save('bob', 'doc-1', copy({ lastSeq: 9 }))
    expect(await store.load('alice', 'doc-1')).toEqual(copy())
    expect((await store.load('bob', 'doc-1'))?.lastSeq).toBe(9)
    expect(await store.load('alice', 'doc-2')).toBeNull()
    await store.remove('alice', 'doc-1')
    expect(await store.load('alice', 'doc-1')).toBeNull()
    expect(await store.load('bob', 'doc-1')).not.toBeNull()
  })

  it('reports unsynced copies for one user only', async () => {
    const store = create()
    await store.save('alice', 'doc-1', copy())
    await store.save('bob', 'doc-1', copy({ unsynced: true }))
    expect(await store.hasUnsynced('alice')).toBe(false)
    expect(await store.hasUnsynced('bob')).toBe(true)
  })

  it('forgets a signed-out user and ignores late writes until they sign in again', async () => {
    const store = create()
    await store.save('alice', 'doc-1', copy({ unsynced: true }))
    await store.save('bob', 'doc-1', copy())
    await store.forgetUser('alice')
    expect(await store.load('alice', 'doc-1')).toBeNull()
    await store.save('alice', 'doc-1', copy()) // an editor closing after sign-out
    expect(await store.load('alice', 'doc-1')).toBeNull()
    expect(await store.load('bob', 'doc-1')).not.toBeNull()

    await store.activate('alice')
    expect(await store.load('bob', 'doc-1')).toBeNull() // someone else's copies go on sign-in
    await store.save('alice', 'doc-1', copy())
    expect(await store.load('alice', 'doc-1')).not.toBeNull()
  })
})
