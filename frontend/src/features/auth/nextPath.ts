/** Where to go after signing in: only same-app paths, never another site (no open redirects). */
export function safeNextPath(next: unknown): string {
  return typeof next === 'string' && next.startsWith('/') && !next.startsWith('//') && !next.startsWith('/\\')
    ? next
    : '/documents'
}
