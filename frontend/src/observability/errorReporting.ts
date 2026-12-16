import * as Sentry from '@sentry/vue'
import type { App } from 'vue'
import { ApiError } from '../api/http'

type Event = Sentry.ErrorEvent
type Breadcrumb = Sentry.Breadcrumb

/** Anything shaped like a JWT (header.payload.signature, base64url). */
const JWT = /eyJ[\w-]+\.[\w-]+\.[\w-]+/g

/** Replaces JWTs in a string. */
export function redact(text: string): string
export function redact(text: string | undefined): string | undefined
export function redact(text: string | undefined): string | undefined {
  return text?.replace(JWT, '[redacted]')
}

/** Drops the query string and fragment, which may carry ids or tokens. */
export function stripQuery(url: string): string {
  const cut = url.search(/[?#]/)
  return cut === -1 ? url : url.slice(0, cut)
}

/**
 * Prepares an event before it leaves the browser: no user, headers, cookies, bodies or query
 * strings, and no tokens in messages. Handled API answers below 500 (wrong password, no access,
 * edit conflicts) are expected and dropped, like the services do with their 4xx.
 */
export function scrubEvent(event: Event, original?: unknown): Event | null {
  if (original instanceof ApiError && original.status < 500) {
    return null
  }
  delete event.user
  delete event.extra
  if (event.request) {
    event.request = event.request.url ? { url: stripQuery(redact(event.request.url)) } : {}
  }
  event.message = redact(event.message)
  for (const ex of event.exception?.values ?? []) {
    ex.value = redact(ex.value)
  }
  event.breadcrumbs = event.breadcrumbs?.map((b) => scrubBreadcrumb(b)).filter((b) => b !== null)
  return event
}

/** Breadcrumbs keep what happened (navigation, request method and status) but not URLs' queries. */
export function scrubBreadcrumb(crumb: Breadcrumb): Breadcrumb | null {
  // Console output can contain anything the app logs.
  if (crumb.category === 'console') {
    return null
  }
  crumb.message = redact(crumb.message)
  if (crumb.data) {
    const data: Record<string, unknown> = {}
    for (const key of ['url', 'from', 'to'] as const) {
      const value = crumb.data[key]
      if (typeof value === 'string') data[key] = stripQuery(redact(value))
    }
    for (const key of ['method', 'status_code'] as const) {
      if (crumb.data[key] !== undefined) data[key] = crumb.data[key]
    }
    crumb.data = data
  }
  return crumb
}

export interface ReportingEnv {
  VITE_SENTRY_DSN?: string
  VITE_SENTRY_ENVIRONMENT?: string
}

/**
 * Sends uncaught errors (Vue errors, unhandled rejections, window errors) to a Sentry-compatible
 * server such as GlitchTip. Off unless `VITE_SENTRY_DSN` is set at build time. No tracing, no
 * session replay, no component props.
 */
export function setupErrorReporting(app: App, env: ReportingEnv = import.meta.env): boolean {
  const dsn = env.VITE_SENTRY_DSN?.trim()
  if (!dsn) {
    return false
  }
  Sentry.init({
    app,
    dsn,
    environment: env.VITE_SENTRY_ENVIRONMENT || 'local',
    // SDK 11 collects all of these by default; none are needed to fix a crash.
    dataCollection: {
      userInfo: false,
      cookies: false,
      httpHeaders: false,
      httpBodies: [],
      urlQueryParams: false,
      graphQL: { document: false, variables: false },
      genAI: { inputs: false, outputs: false },
      mcp: { inputs: false, outputs: false },
    },
    attachProps: false,
    sendClientReports: false,
    beforeSend: (event, hint) => scrubEvent(event, hint.originalException),
    beforeBreadcrumb: (crumb) => scrubBreadcrumb(crumb),
  })
  return true
}
