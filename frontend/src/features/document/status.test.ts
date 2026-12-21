import { describe, expect, it } from 'vitest'
import { closedReason, saveLabel } from './status'

describe('document status', () => {
  it('labels the save state', () => {
    expect(saveLabel(false, { kind: 'saved', revision: 1 })).toBe('Read only')
    expect(saveLabel(true, { kind: 'saved', revision: 1 })).toBe('All changes saved')
    expect(saveLabel(true, { kind: 'pending' } as never)).toBe('Saving…')
    expect(saveLabel(true, { kind: 'rejected', message: 'Too large' } as never)).toBe('Not saved: Too large')
  })

  it('explains why the live session ended', () => {
    expect(closedReason(4403)).toMatch(/no longer have access/)
    expect(closedReason(4404)).toMatch(/no longer have access/)
    expect(closedReason(4401)).toMatch(/expired/)
    expect(closedReason(1011)).toMatch(/Reload/)
  })
})
