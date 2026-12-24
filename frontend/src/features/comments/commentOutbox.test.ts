import { describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/http'
import { CommentOutbox, memoryOutboxStorage, type QueuedComment, type Sender } from './commentOutbox'

const offline = () => new TypeError('Failed to fetch')
const draft = (over: Partial<QueuedComment> = {}) => ({
  userId: 'alice', documentId: 'doc-1', parentId: null, text: 'hello', type: 'DOUBT' as const, ...over,
})

function outbox(send: Sender, storage = memoryOutboxStorage()) {
  let n = 0
  return { box: new CommentOutbox(storage, send, () => `key-${++n}`), storage }
}

describe('comment outbox', () => {
  it('posts at once when online and keeps nothing', async () => {
    const send = vi.fn<Sender>().mockResolvedValue({})
    const { box, storage } = outbox(send)
    expect(await box.submit(draft())).toEqual({ status: 'sent' })
    expect(send).toHaveBeenCalledWith(expect.objectContaining({ key: 'key-1', text: 'hello' }))
    expect(box.items).toHaveLength(0)
    expect(storage.read()).toHaveLength(0)
  })

  it('keeps a comment written offline and posts it later with the same key', async () => {
    const send = vi.fn<Sender>().mockRejectedValueOnce(offline()).mockResolvedValue({})
    const { box, storage } = outbox(send)
    expect(await box.submit(draft())).toEqual({ status: 'queued' })
    expect(storage.read()).toHaveLength(1)
    expect(box.pending('alice', 'doc-1')).toHaveLength(1)

    // A reload: a new outbox reads the same storage.
    const again = new CommentOutbox(storage, send)
    expect(await again.flush('alice')).toBe(1)
    expect(send.mock.calls.map(([item]) => item.key)).toEqual(['key-1', 'key-1'])
    expect(storage.read()).toHaveLength(0)
  })

  it('posts in order and stops at the first network failure', async () => {
    const sent: string[] = []
    let online = false
    const send: Sender = async (item) => {
      if (!online) throw offline()
      sent.push(item.text)
    }
    const { box } = outbox(send)
    await box.submit(draft({ text: 'first' }))
    await box.submit(draft({ text: 'second' }))
    expect(await box.flush('alice')).toBe(0)
    online = true
    expect(await box.flush('alice')).toBe(2)
    expect(sent).toEqual(['first', 'second'])
  })

  it('a request refused right away is not queued', async () => {
    const send = vi.fn<Sender>().mockRejectedValue(new ApiError(400, 'VALIDATION_FAILED', 'Too long'))
    const { box } = outbox(send)
    const result = await box.submit(draft())
    expect(result.status).toBe('refused')
    expect(box.items).toHaveLength(0)
  })

  it('a queued comment refused later is kept with the reason until discarded', async () => {
    const send = vi.fn<Sender>().mockRejectedValueOnce(offline())
      .mockRejectedValueOnce(new ApiError(404, 'DOCUMENT_NOT_FOUND', 'Document not found.'))
    const { box } = outbox(send)
    await box.submit(draft())
    expect(await box.flush('alice')).toBe(0)
    expect(box.items[0]?.error).toBe('Document not found.')
    expect(await box.flush('alice')).toBe(0) // refused items aren't retried
    expect(send).toHaveBeenCalledTimes(2)
    box.discard(box.items[0]!.key)
    expect(box.items).toHaveLength(0)
  })

  it('a 409 from a racing duplicate and 503s are retried', async () => {
    const send = vi.fn<Sender>().mockRejectedValueOnce(new ApiError(409, 'CONFLICT', 'conflict'))
      .mockRejectedValueOnce(new ApiError(503, 'UNAVAILABLE', 'down')).mockResolvedValue({})
    const { box } = outbox(send)
    expect((await box.submit(draft())).status).toBe('queued')
    expect(await box.flush('alice')).toBe(0)
    expect(await box.flush('alice')).toBe(1)
  })

  it('belongs to one account: sign-out forgets, sign-in keeps only the new user', async () => {
    const send = vi.fn<Sender>().mockRejectedValue(offline())
    const { box } = outbox(send)
    await box.submit(draft({ userId: 'alice' }))
    await box.submit(draft({ userId: 'bob' }))
    expect(box.hasPending('alice')).toBe(true)
    box.keepOnly('bob')
    expect(box.hasPending('alice')).toBe(false)
    expect(await box.flush('alice')).toBe(0)
    box.forgetUser('bob')
    expect(box.items).toHaveLength(0)
  })
})
