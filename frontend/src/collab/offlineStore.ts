/**
 * Copies of open documents kept on this device, so text typed while the network is down survives
 * a closed tab or a crash and is sent once the session reconnects.
 *
 * A copy belongs to one user and one co-editing lineage (`roomId`): its Yjs state was seeded from
 * that lineage's base text, so it can only be merged back into the same room. Copies are removed
 * when the user signs out, and other users' copies are removed when someone signs in.
 */

/** Local text that couldn't be merged, kept until the user uses or discards it. */
export interface OfflineDraft {
  text: string
  /** `replaced`: the document was replaced outside the session; `read-only`: edit access was lost. */
  reason: 'replaced' | 'read-only'
  at: number
}

export interface OfflineCopy {
  /** The lineage the state belongs to. */
  roomId: string
  /** Y.encodeStateAsUpdate of the local doc (base, server log and local edits). */
  state: Uint8Array
  /** Highest server seq already applied. */
  lastSeq: number
  canEdit: boolean
  /** True while some local edits haven't been acknowledged by the server. */
  unsynced: boolean
  updatedAt: number
  draft?: OfflineDraft | null
}

export interface OfflineStore {
  load(userId: string, documentId: string): Promise<OfflineCopy | null>
  save(userId: string, documentId: string, copy: OfflineCopy): Promise<void>
  remove(userId: string, documentId: string): Promise<void>
  /** True if any of the user's copies holds edits the server hasn't acknowledged. */
  hasUnsynced(userId: string): Promise<boolean>
  /** Deletes the user's copies; later saves for them are ignored until {@link activate}. */
  forgetUser(userId: string): Promise<void>
  /** Marks {@code userId} as the signed-in user and deletes every other user's copies. */
  activate(userId: string): Promise<void>
}

interface Row extends OfflineCopy {
  key: string
  userId: string
  documentId: string
}

const keyOf = (userId: string, documentId: string) => `${userId}:${documentId}`

/** Guards against an editor that is closing writing a copy back after its user signed out. */
abstract class GuardedStore implements OfflineStore {
  private readonly forgotten = new Set<string>()

  async save(userId: string, documentId: string, copy: OfflineCopy): Promise<void> {
    if (this.forgotten.has(userId)) return
    await this.put({ ...copy, key: keyOf(userId, documentId), userId, documentId })
  }

  async forgetUser(userId: string): Promise<void> {
    this.forgotten.add(userId)
    await this.deleteWhere((row) => row.userId === userId)
  }

  async activate(userId: string): Promise<void> {
    this.forgotten.delete(userId)
    await this.deleteWhere((row) => row.userId !== userId)
  }

  async hasUnsynced(userId: string): Promise<boolean> {
    return (await this.all()).some((row) => row.userId === userId && row.unsynced)
  }

  async load(userId: string, documentId: string): Promise<OfflineCopy | null> {
    const row = await this.get(keyOf(userId, documentId))
    if (!row) return null
    const { key: _key, userId: _user, documentId: _doc, ...copy } = row
    return copy
  }

  async remove(userId: string, documentId: string): Promise<void> {
    await this.deleteWhere((row) => row.key === keyOf(userId, documentId))
  }

  protected abstract get(key: string): Promise<Row | undefined>
  protected abstract put(row: Row): Promise<void>
  protected abstract all(): Promise<Row[]>
  protected abstract deleteWhere(match: (row: Row) => boolean): Promise<void>
}

/** For tests and browsers without IndexedDB (copies then last only as long as the tab). */
export class MemoryOfflineStore extends GuardedStore {
  private readonly rows = new Map<string, Row>()

  protected async get(key: string) {
    const row = this.rows.get(key)
    return row && { ...row, state: row.state.slice() }
  }

  protected async put(row: Row) {
    this.rows.set(row.key, { ...row, state: row.state.slice() })
  }

  protected async all() {
    return [...this.rows.values()]
  }

  protected async deleteWhere(match: (row: Row) => boolean) {
    for (const [key, row] of this.rows) if (match(row)) this.rows.delete(key)
  }
}

const DB_NAME = 'doculab-offline'
const STORE = 'copies'

function request<T>(req: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result)
    req.onerror = () => reject(req.error)
  })
}

export class IndexedDbOfflineStore extends GuardedStore {
  private db: Promise<IDBDatabase> | null = null

  constructor(private readonly factory: IDBFactory = indexedDB) {
    super()
  }

  private open(): Promise<IDBDatabase> {
    this.db ??= new Promise((resolve, reject) => {
      const req = this.factory.open(DB_NAME, 1)
      req.onupgradeneeded = () => req.result.createObjectStore(STORE, { keyPath: 'key' })
      req.onsuccess = () => resolve(req.result)
      req.onerror = () => reject(req.error)
    })
    return this.db
  }

  private async store(mode: IDBTransactionMode): Promise<IDBObjectStore> {
    return (await this.open()).transaction(STORE, mode).objectStore(STORE)
  }

  protected async get(key: string) {
    return request((await this.store('readonly')).get(key) as IDBRequest<Row | undefined>)
  }

  protected async put(row: Row) {
    await request((await this.store('readwrite')).put(row))
  }

  protected async all() {
    return request((await this.store('readonly')).getAll() as IDBRequest<Row[]>)
  }

  protected async deleteWhere(match: (row: Row) => boolean) {
    const store = await this.store('readwrite')
    await new Promise<void>((resolve, reject) => {
      const cursor = store.openCursor()
      cursor.onerror = () => reject(cursor.error)
      cursor.onsuccess = () => {
        const c = cursor.result
        if (!c) return resolve()
        if (match(c.value as Row)) c.delete()
        c.continue()
      }
    })
  }
}

/** The app's store: IndexedDB when the browser has it. */
export const offlineStore: OfflineStore =
  typeof indexedDB === 'undefined' ? new MemoryOfflineStore() : new IndexedDbOfflineStore()
