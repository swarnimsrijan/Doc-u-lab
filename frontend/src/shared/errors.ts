import { ApiError } from '../api/http'

export interface ErrorOverrides {
  /** Friendlier text for specific HTTP statuses, e.g. `{ 404: 'No such user.' }`. */
  status?: Record<number, string>
  /** Friendlier text for specific service error codes, e.g. `{ NOTHING_TO_PUBLISH: '…' }`. */
  code?: Record<string, string>
}

/**
 * Turns anything thrown by an API call into text for the user. Service errors show their own
 * message (or an override); anything else (network down, a bug) shows the fallback.
 */
export function errorMessage(e: unknown, fallback: string, overrides: ErrorOverrides = {}): string {
  if (!(e instanceof ApiError)) return fallback
  return overrides.code?.[e.code] ?? overrides.status?.[e.status] ?? e.message
}
