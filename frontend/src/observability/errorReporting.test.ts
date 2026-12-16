import { describe, expect, it } from 'vitest'
import { createApp } from 'vue'
import type { ErrorEvent } from '@sentry/vue'
import { ApiError } from '../api/http'
import { redact, scrubBreadcrumb, scrubEvent, setupErrorReporting, stripQuery } from './errorReporting'
import { contentSecurityPolicy, reportingOrigin } from './csp'

const jwt = 'eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.c2lnbmF0dXJl'

function event(overrides: Partial<ErrorEvent> = {}): ErrorEvent {
  return { type: undefined, ...overrides } as ErrorEvent
}

describe('error reporting', () => {
  it('stays off without a DSN', () => {
    expect(setupErrorReporting(createApp({}), {})).toBe(false)
    expect(setupErrorReporting(createApp({}), { VITE_SENTRY_DSN: '  ' })).toBe(false)
  })

  it('redacts tokens and strips query strings', () => {
    expect(redact(`Bearer ${jwt} failed`)).toBe('Bearer [redacted] failed')
    expect(stripQuery('http://x/api/v1/documents?q=secret#frag')).toBe('http://x/api/v1/documents')
    expect(stripQuery('http://x/a')).toBe('http://x/a')
  })

  it('removes user, headers, cookies, bodies and tokens from events', () => {
    const scrubbed = scrubEvent(
      event({
        message: `token ${jwt}`,
        user: { id: '1', email: 'a@b.c' },
        extra: { body: 'document text' },
        request: {
          url: 'http://127.0.0.1:5173/documents/5?share=abc',
          headers: { Authorization: `Bearer ${jwt}` },
          cookies: { s: '1' },
          data: '{"password":"x"}',
        },
        exception: { values: [{ type: 'Error', value: `bad ${jwt}` }] },
      }),
    )!
    expect(scrubbed.user).toBeUndefined()
    expect(scrubbed.extra).toBeUndefined()
    expect(scrubbed.request).toEqual({ url: 'http://127.0.0.1:5173/documents/5' })
    expect(scrubbed.message).toBe('token [redacted]')
    expect(scrubbed.exception?.values?.[0]?.value).toBe('bad [redacted]')
    expect(JSON.stringify(scrubbed)).not.toContain(jwt)
  })

  it('drops expected API errors but keeps server failures', () => {
    expect(scrubEvent(event(), new ApiError(409, 'EDIT_CONFLICT', 'conflict'))).toBeNull()
    expect(scrubEvent(event(), new ApiError(403, 'FORBIDDEN', 'no'))).toBeNull()
    expect(scrubEvent(event(), new ApiError(503, 'UNAVAILABLE', 'down'))).not.toBeNull()
    expect(scrubEvent(event(), new Error('boom'))).not.toBeNull()
  })

  it('keeps breadcrumb basics, drops console output and URL queries', () => {
    expect(scrubBreadcrumb({ category: 'console', message: 'anything' })).toBeNull()
    const crumb = scrubBreadcrumb({
      category: 'fetch',
      data: { method: 'PUT', url: `/api/v1/documents/1?t=${jwt}`, status_code: 500, request_body_size: 9 },
    })!
    expect(crumb.data).toEqual({ method: 'PUT', url: '/api/v1/documents/1', status_code: 500 })
    const nav = scrubBreadcrumb({ category: 'navigation', data: { from: '/login?next=x', to: '/documents' } })!
    expect(nav.data).toEqual({ from: '/login', to: '/documents' })
  })
})

describe('content security policy', () => {
  it('allows only the app origin without a DSN', () => {
    expect(contentSecurityPolicy()).toContain("connect-src 'self' ws: wss:;")
    expect(reportingOrigin('')).toBeUndefined()
  })

  it('adds just the DSN origin, never its key', () => {
    const csp = contentSecurityPolicy('http://publickey@127.0.0.1:8100/1')
    expect(csp).toContain("connect-src 'self' ws: wss: http://127.0.0.1:8100;")
    expect(csp).not.toContain('publickey')
  })

  it('rejects DSNs that are not http(s) URLs', () => {
    expect(() => reportingOrigin('not a url')).toThrow()
    expect(() => reportingOrigin('javascript:alert(1)')).toThrow()
  })
})
