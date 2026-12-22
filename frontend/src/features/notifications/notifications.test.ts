import { afterEach, beforeEach, describe as group, expect, it, vi } from 'vitest'
import type { AppNotification } from '../../api/types'
import { badge, describe, linkFor } from './describe'

const base: AppNotification = {
  notificationId: 'n1',
  type: 'COMMENT_ADDED',
  actorId: 'u1',
  actorName: 'alice',
  documentId: 'd1',
  documentTitle: 'Plan',
  commentId: 'c1',
  excerpt: 'hello',
  createdAt: '2026-12-22T10:00:00Z',
  read: false,
}

group('describe', () => {
  it('says who did what on which document', () => {
    expect(describe({ ...base, type: 'DOCUMENT_SHARED' })).toBe('alice shared “Plan” with you')
    expect(describe({ ...base, type: 'MENTION' })).toBe('alice mentioned you on “Plan”')
    expect(describe({ ...base, type: 'COMMENT_REPLY' })).toBe('alice replied to your comment on “Plan”')
    expect(describe(base)).toBe('alice commented on “Plan”')
  })

  it('falls back when names are unknown', () => {
    expect(describe({ ...base, actorName: null, documentTitle: null })).toBe('Someone commented on a document')
  })

  it('links to the document', () => {
    expect(linkFor(base)).toBe('/documents/d1')
    expect(linkFor({ ...base, documentId: null })).toBe('/documents')
  })

  it('caps the badge', () => {
    expect([0, 1, 99, 100].map(badge)).toEqual(['', '1', '99', '99+'])
  })
})

group('inbox', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.resetModules()
    vi.stubGlobal('fetch', fetchMock)
    fetchMock.mockReset()
  })
  afterEach(() => vi.unstubAllGlobals())

  const reply = (status: number, data: unknown) =>
    Promise.resolve(new Response(JSON.stringify({ success: status < 400, data }), { status }))

  it('marks one read optimistically and takes the count from the answer', async () => {
    fetchMock.mockImplementation(() => reply(200, { marked: 1, unread: 4 }))
    const { inbox, markRead } = await import('./useNotifications')
    const n = { ...base }

    await markRead(n)

    expect(n.read).toBe(true)
    expect(inbox.unread).toBe(4)
    expect(String(fetchMock.mock.calls[0]?.[0])).toBe('/api/v1/notifications/n1/read')
  })

  it('hides itself when the service is unavailable, and recovers', async () => {
    fetchMock.mockImplementationOnce(() => reply(502, null))
    const { inbox, refreshCount } = await import('./useNotifications')

    await refreshCount()
    expect(inbox.available).toBe(false)

    fetchMock.mockImplementationOnce(() => reply(200, { unread: 2 }))
    await refreshCount()
    expect(inbox.available).toBe(true)
    expect(inbox.unread).toBe(2)
  })

  it('forgets everything when polling stops (sign-out)', async () => {
    fetchMock.mockImplementation(() => reply(200, { unread: 3 }))
    const { inbox, refreshCount, stopPolling } = await import('./useNotifications')
    await refreshCount()

    stopPolling()

    expect(inbox.unread).toBe(0)
    expect(inbox.items).toEqual([])
  })
})
