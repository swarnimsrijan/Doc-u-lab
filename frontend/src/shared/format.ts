/** A timestamp in the reader's locale, e.g. "21/12/2026, 10:04:05". */
export const formatDateTime = (iso: string): string => new Date(iso).toLocaleString()

/** "just now", "5 min ago", "3 h ago", then the date. For lists where exact times are noise. */
export function formatRelative(iso: string, now = Date.now()): string {
  const seconds = Math.round((now - new Date(iso).getTime()) / 1000)
  if (seconds < 45) return 'just now'
  const minutes = Math.round(seconds / 60)
  if (minutes < 60) return `${minutes} min ago`
  const hours = Math.round(minutes / 60)
  if (hours < 24) return `${hours} h ago`
  return new Date(iso).toLocaleDateString()
}

/** Up to two letters for an avatar. */
export const initials = (name: string): string => name.slice(0, 2).toUpperCase()
