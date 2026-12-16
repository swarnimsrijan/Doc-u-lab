import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, accessToken } from './http'
import { session, signIn, signOut } from '../auth/session'
import type { AuthResponse } from './types'

const user = { userId: 'u1', email: 'a@example.test', username: 'alice', role: 'USER' as const }
const auth = (access: string, refresh = 'refresh-1', expiresIn = 900): AuthResponse => ({
  accessToken: access, refreshToken: refresh, tokenType: 'Bearer', expiresIn, user,
})
const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

let calls: { url: string; init: RequestInit }[]

beforeEach(() => {
  calls = []
  sessionStorage.clear()
  signOut()
})
afterEach(() => vi.unstubAllGlobals())

function stubFetch(handler: (url: string, init: RequestInit) => Response) {
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit = {}) => {
    calls.push({ url, init })
    return handler(url, init)
  }))
}

const authHeader = (i: number) => (calls[i]?.init.headers as Record<string, string>)?.Authorization

describe('api', () => {
  it('sends the bearer token and unwraps data', async () => {
    signIn(auth('access-1'))
    stubFetch(() => json(200, { success: true, data: { ok: 1 } }))
    expect(await api('/api/v1/users/me')).toEqual({ ok: 1 })
    expect(authHeader(0)).toBe('Bearer access-1')
  })

  it('turns error bodies into ApiError with code, message and details', async () => {
    signIn(auth('access-1'))
    stubFetch(() => json(409, { errorCode: 'EDIT_CONFLICT', errorMessage: 'changed', details: { currentRevision: 4 } }))
    const err = await api('/x').catch((e: unknown) => e)
    expect(err).toBeInstanceOf(ApiError)
    expect(err).toMatchObject({ status: 409, code: 'EDIT_CONFLICT', message: 'changed', details: { currentRevision: 4 } })
  })

  it('refreshes once on 401 and retries with the new token', async () => {
    signIn(auth('old-access'))
    stubFetch((url, init) => {
      if (url === '/api/v1/auth/refresh') return json(200, { data: auth('new-access', 'refresh-2') })
      const header = (init.headers as Record<string, string>).Authorization
      return header === 'Bearer new-access' ? json(200, { data: 'fine' }) : json(401, { errorCode: 'UNAUTHORIZED' })
    })
    expect(await api('/api/v1/documents')).toBe('fine')
    expect(calls.map((c) => c.url)).toEqual(['/api/v1/documents', '/api/v1/auth/refresh', '/api/v1/documents'])
    expect(JSON.parse(String(calls[1]?.init.body))).toEqual({ refreshToken: 'refresh-1' })
    expect(sessionStorage.getItem('doculab.refreshToken')).toBe('refresh-2')
  })

  it('signs out when the refresh token is rejected', async () => {
    signIn(auth('old-access'))
    stubFetch((url) => (url === '/api/v1/auth/refresh' ? json(401, {}) : json(401, { errorCode: 'UNAUTHORIZED' })))
    await expect(api('/api/v1/documents')).rejects.toMatchObject({ status: 401 })
    expect(session.user).toBeNull()
    expect(sessionStorage.getItem('doculab.refreshToken')).toBeNull()
  })

  it('refreshes ahead of time when the access token is about to expire', async () => {
    signIn(auth('nearly-expired', 'refresh-1', 10))
    stubFetch(() => json(200, { data: auth('fresh') }))
    expect(await accessToken()).toBe('fresh')
  })

  it('shares one refresh between concurrent requests', async () => {
    signIn(auth('stale', 'refresh-1', 1))
    stubFetch((url) => (url === '/api/v1/auth/refresh' ? json(200, { data: auth('fresh') }) : json(200, { data: 1 })))
    await Promise.all([api('/a'), api('/b'), api('/c')])
    expect(calls.filter((c) => c.url === '/api/v1/auth/refresh')).toHaveLength(1)
  })

  it('does not send a token on public calls', async () => {
    signIn(auth('access-1'))
    stubFetch(() => json(200, { data: auth('x') }))
    await api('/api/v1/auth/login', { method: 'POST', body: {}, auth: false })
    expect(authHeader(0)).toBeUndefined()
  })
})
