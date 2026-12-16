/**
 * The Content-Security-Policy for index.html. Connections go to the app's own origin (REST and
 * the WebSocket) and, when error reporting is on, to the error server's origin only.
 */
export function contentSecurityPolicy(sentryDsn?: string): string {
  const connect = ["'self'", 'ws:', 'wss:']
  const reportTo = reportingOrigin(sentryDsn)
  if (reportTo) connect.push(reportTo)
  return [
    "default-src 'self'",
    `connect-src ${connect.join(' ')}`,
    "img-src 'self' data:",
    "style-src 'self' 'unsafe-inline'",
    "script-src 'self'",
    "object-src 'none'",
    "base-uri 'none'",
    "form-action 'self'",
  ].join('; ')
}

/** The DSN's origin, or nothing when it's empty. Rejects anything that isn't an http(s) URL. */
export function reportingOrigin(sentryDsn?: string): string | undefined {
  const dsn = sentryDsn?.trim()
  if (!dsn) return undefined
  let url: URL
  try {
    url = new URL(dsn)
  } catch {
    throw new Error('VITE_SENTRY_DSN is not a URL')
  }
  if (url.protocol !== 'http:' && url.protocol !== 'https:') {
    throw new Error('VITE_SENTRY_DSN must be an http(s) URL')
  }
  return url.origin
}
