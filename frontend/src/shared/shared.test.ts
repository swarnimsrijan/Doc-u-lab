import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/http'
import { errorMessage } from './errors'
import { formatRelative, initials } from './format'
import { useAction } from './useAction'

describe('errorMessage', () => {
  const conflict = new ApiError(409, 'NOTHING_TO_PUBLISH', 'Nothing to publish')
  const missing = new ApiError(404, 'USER_NOT_FOUND', 'User not found')

  it('uses the service message, then overrides by code and status', () => {
    expect(errorMessage(missing, 'fallback')).toBe('User not found')
    expect(errorMessage(missing, 'fallback', { status: { 404: 'No such user.' } })).toBe('No such user.')
    expect(errorMessage(conflict, 'fallback', { code: { NOTHING_TO_PUBLISH: 'Nothing changed.' }, status: { 409: 'x' } }))
      .toBe('Nothing changed.')
  })

  it('falls back for anything that is not a service error', () => {
    expect(errorMessage(new TypeError('Failed to fetch'), 'Could not reach the server.')).toBe('Could not reach the server.')
  })
})

describe('format', () => {
  const now = Date.parse('2026-12-21T12:00:00Z')
  it('formats relative times', () => {
    expect(formatRelative('2026-12-21T11:59:40Z', now)).toBe('just now')
    expect(formatRelative('2026-12-21T11:55:00Z', now)).toBe('5 min ago')
    expect(formatRelative('2026-12-21T09:00:00Z', now)).toBe('3 h ago')
    expect(formatRelative('2026-12-10T09:00:00Z', now)).toBe(new Date('2026-12-10T09:00:00Z').toLocaleDateString())
  })
  it('makes initials', () => expect(initials('alice')).toBe('AL'))
})

describe('useAction', () => {
  it('tracks busy and returns the result', async () => {
    const { busy, error, run } = useAction()
    const pending = run(async () => 42)
    expect(busy.value).toBe(true)
    expect(await pending).toBe(42)
    expect(busy.value).toBe(false)
    expect(error.value).toBeNull()
  })

  it('turns failures into a message and clears it on the next run', async () => {
    const { error, run } = useAction()
    expect(await run(() => Promise.reject(new ApiError(403, 'FORBIDDEN', 'No access')), 'oops')).toBeUndefined()
    expect(error.value).toBe('No access')
    await run(async () => 1)
    expect(error.value).toBeNull()
  })
})
