import type { AuthResponse } from './types'
import { accessTokenStale, session, signIn, signOut, storedRefreshToken } from '../auth/session'

/** An error answer from a service: `{errorCode, errorMessage, details?}`. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    readonly details?: Record<string, unknown>,
  ) {
    super(message)
  }
}

let refreshing: Promise<string | null> | null = null

/** Exchanges the refresh token for new tokens; one request at a time. Null means signed out. */
export function refreshAccessToken(): Promise<string | null> {
  const refreshToken = storedRefreshToken()
  if (!refreshToken) {
    return Promise.resolve(null)
  }
  refreshing ??= (async () => {
    try {
      const res = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      })
      if (!res.ok) {
        signOut()
        return null
      }
      const body = (await res.json()) as { data: AuthResponse }
      signIn(body.data)
      return body.data.accessToken
    } catch {
      return null
    } finally {
      refreshing = null
    }
  })()
  return refreshing
}

/** A valid access token, refreshing it first if it's about to expire. */
export async function accessToken(): Promise<string | null> {
  if (accessTokenStale()) {
    return refreshAccessToken()
  }
  return session.accessToken
}

interface RequestOptions {
  method?: string
  body?: unknown
  auth?: boolean
  headers?: Record<string, string>
}

/** Calls a service and returns the `data` of its `{success, message, data}` envelope. */
export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, auth = true, headers = {} } = options
  const send = async (token: string | null) =>
    fetch(path, {
      method,
      headers: {
        ...headers,
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(auth && token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })

  let res = await send(auth ? await accessToken() : null)
  if (res.status === 401 && auth) {
    // The token may have been revoked or expired early; try one refresh.
    const fresh = await refreshAccessToken()
    if (fresh) {
      res = await send(fresh)
    }
  }
  if (res.status === 204) {
    return undefined as T
  }
  const text = await res.text()
  const json = text ? (JSON.parse(text) as Record<string, unknown>) : {}
  if (!res.ok) {
    throw new ApiError(
      res.status,
      String(json.errorCode ?? 'HTTP_' + res.status),
      String(json.errorMessage ?? res.statusText ?? 'Request failed'),
      json.details as Record<string, unknown> | undefined,
    )
  }
  return json.data as T
}

/** Downloads a file with the bearer token (an <a href> can't send it). */
export async function download(path: string): Promise<{ blob: Blob; filename: string }> {
  const token = await accessToken()
  const res = await fetch(path, { headers: token ? { Authorization: `Bearer ${token}` } : {} })
  if (!res.ok) {
    throw new ApiError(res.status, 'DOWNLOAD_FAILED', 'Download failed')
  }
  const disposition = res.headers.get('Content-Disposition') ?? ''
  const filename = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? 'document'
  return { blob: await res.blob(), filename }
}
