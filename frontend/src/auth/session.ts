import { reactive, readonly } from 'vue'
import type { AuthResponse, User } from '../api/types'

/**
 * Who is signed in. The access token (15 min) is kept in memory only. The refresh token is kept
 * in sessionStorage so a reload doesn't sign you out; it's per tab and cleared when the tab
 * closes. Neither is ever put in a URL or logged.
 */
const REFRESH_KEY = 'doculab.refreshToken'

interface SessionState {
  user: User | null
  accessToken: string | null
  /** Epoch millis when the access token expires. */
  expiresAt: number
}

const state = reactive<SessionState>({ user: null, accessToken: null, expiresAt: 0 })

export const session = readonly(state)

export function signIn(auth: AuthResponse, now = Date.now()): void {
  state.user = auth.user
  state.accessToken = auth.accessToken
  state.expiresAt = now + auth.expiresIn * 1000
  sessionStorage.setItem(REFRESH_KEY, auth.refreshToken)
}

export function signOut(): void {
  state.user = null
  state.accessToken = null
  state.expiresAt = 0
  sessionStorage.removeItem(REFRESH_KEY)
}

export function storedRefreshToken(): string | null {
  return sessionStorage.getItem(REFRESH_KEY)
}

export function setUser(user: User): void {
  state.user = user
}

/** True when the access token is missing or expires within {@code marginMs}. */
export function accessTokenStale(marginMs = 30_000, now = Date.now()): boolean {
  return !state.accessToken || state.expiresAt - marginMs <= now
}
