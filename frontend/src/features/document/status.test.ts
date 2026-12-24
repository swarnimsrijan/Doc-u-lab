import { describe, expect, it } from 'vitest'
import { closedReason, draftMessage, saveLabel } from './status'

describe('document status', () => {
  it('labels the save state', () => {
    expect(saveLabel(false, { kind: 'saved', revision: 1 })).toBe('Read only')
    expect(saveLabel(true, { kind: 'saved', revision: 1 })).toBe('All changes saved')
    expect(saveLabel(true, { kind: 'pending' } as never)).toBe('Saving…')
    expect(saveLabel(true, { kind: 'rejected', message: 'Too large' } as never)).toBe('Not saved: Too large')
  })

  it('says where edits are while offline or syncing', () => {
    const saved = { kind: 'saved', revision: 1 } as const
    expect(saveLabel(true, saved, { connection: 'reconnecting', unsynced: true })).toBe('Offline · edits kept on this device')
    expect(saveLabel(true, saved, { connection: 'reconnecting', unsynced: false })).toBe('Offline · all changes saved')
    expect(saveLabel(false, saved, { connection: 'reconnecting', unsynced: false })).toBe('Read only · offline')
    expect(saveLabel(true, saved, { connection: 'connecting', unsynced: false })).toBe('Connecting…')
    expect(saveLabel(true, saved, { connection: 'closed', unsynced: true })).toBe('Not synced · edits kept on this device')
    expect(saveLabel(true, saved, { connection: 'live', unsynced: true })).toBe('Syncing…')
    expect(saveLabel(true, saved, { connection: 'live', unsynced: false })).toBe('All changes saved')
  })

  it('explains why offline edits were kept aside', () => {
    expect(draftMessage('replaced')).toMatch(/replaced while you were offline/)
    expect(draftMessage('read-only')).toMatch(/can't edit this document/)
  })

  it('explains why the live session ended', () => {
    expect(closedReason(4403)).toMatch(/no longer have access/)
    expect(closedReason(4404)).toMatch(/no longer have access/)
    expect(closedReason(4401)).toMatch(/expired/)
    expect(closedReason(1011)).toMatch(/Reload/)
  })
})
