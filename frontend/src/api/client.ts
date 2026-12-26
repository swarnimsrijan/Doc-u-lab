import { api, download } from './http'
import type {
  AppNotification,
  AuditEvent,
  AuditQuery,
  AuthResponse,
  Collaborator,
  CommentNode,
  CommentType,
  DocumentDetail,
  DocumentSummary,
  DocumentType,
  MarkReadResult,
  Page,
  SearchResult,
  ShareRole,
  User,
  UserSummary,
  Version,
  VersionSummary,
} from './types'

const enc = encodeURIComponent

export const auth = {
  register: (email: string, username: string, password: string) =>
    api<AuthResponse>('/api/v1/auth/register', { method: 'POST', body: { email, username, password }, auth: false }),
  login: (identifier: string, password: string) =>
    api<AuthResponse>('/api/v1/auth/login', { method: 'POST', body: { identifier, password }, auth: false }),
}

export const users = {
  me: () => api<User>('/api/v1/users/me'),
  lookup: (identifier: string) => api<UserSummary>(`/api/v1/users/lookup?identifier=${enc(identifier)}`),
  get: (userId: string) => api<UserSummary>(`/api/v1/users/${enc(userId)}`),
}

export const documents = {
  list: (page = 0) => api<Page<DocumentSummary>>(`/api/v1/documents?page=${page}&size=50`),
  get: (id: string) => api<DocumentDetail>(`/api/v1/documents/${enc(id)}`),
  /** Titles and content of the documents you can open; every word must match (as a prefix). */
  search: (q: string, page = 0, size = 20) =>
    api<Page<SearchResult>>(`/api/v1/documents/search?q=${enc(q)}&page=${page}&size=${size}`),
  create: (type: DocumentType, title?: string) =>
    api<DocumentDetail>('/api/v1/documents', { method: 'POST', body: { type, title: title || null } }),
  rename: (id: string, title: string) =>
    api<DocumentDetail>(`/api/v1/documents/${enc(id)}`, { method: 'PATCH', body: { title } }),
  remove: (id: string) => api<void>(`/api/v1/documents/${enc(id)}`, { method: 'DELETE' }),
  download: (id: string) => download(`/api/v1/documents/${enc(id)}/download`),
}

export const sharing = {
  list: (id: string) => api<Collaborator[]>(`/api/v1/documents/${enc(id)}/collaborators`),
  share: (id: string, userId: string, role: ShareRole) =>
    api<Collaborator>(`/api/v1/documents/${enc(id)}/collaborators/${enc(userId)}`, { method: 'PUT', body: { role } }),
  revoke: (id: string, userId: string) =>
    api<void>(`/api/v1/documents/${enc(id)}/collaborators/${enc(userId)}`, { method: 'DELETE' }),
}

export const versions = {
  list: async (id: string) =>
    (await api<Page<VersionSummary>>(`/api/v1/documents/${enc(id)}/versions?size=100`)).content,
  get: (id: string, n: number) => api<Version>(`/api/v1/documents/${enc(id)}/versions/${n}`),
  publish: (id: string, changeSummary?: string) =>
    api<VersionSummary>(`/api/v1/documents/${enc(id)}/versions`, {
      method: 'POST',
      body: { changeSummary: changeSummary || null },
    }),
}

export const comments = {
  thread: (id: string) => api<CommentNode[]>(`/api/v1/documents/${enc(id)}/comments`),
  /** {@code key} (a UUID) makes the request safe to retry: comment-service creates it once. */
  add: (id: string, text: string, type: CommentType, key?: string) =>
    api<CommentNode>(`/api/v1/documents/${enc(id)}/comments`, {
      method: 'POST',
      body: { text, type },
      headers: key ? { 'Idempotency-Key': key } : {},
    }),
  reply: (id: string, commentId: string, text: string, key?: string) =>
    api<CommentNode>(`/api/v1/documents/${enc(id)}/comments/${enc(commentId)}/replies`, {
      method: 'POST',
      body: { text },
      headers: key ? { 'Idempotency-Key': key } : {},
    }),
  remove: (id: string, commentId: string) =>
    api<void>(`/api/v1/documents/${enc(id)}/comments/${enc(commentId)}`, { method: 'DELETE' }),
}

export const notifications = {
  list: (page = 0, size = 20) => api<Page<AppNotification>>(`/api/v1/notifications?page=${page}&size=${size}`),
  unreadCount: async () => (await api<{ unread: number }>('/api/v1/notifications/unread-count')).unread,
  markRead: (id: string) => api<MarkReadResult>(`/api/v1/notifications/${enc(id)}/read`, { method: 'POST' }),
  markAllRead: () => api<MarkReadResult>('/api/v1/notifications/read-all', { method: 'POST' }),
}

export const audit = {
  /** Admins only (403 otherwise). Newest first. */
  search: (query: AuditQuery = {}) => {
    const params = new URLSearchParams()
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== '') params.set(key, String(value))
    }
    const qs = params.toString()
    return api<Page<AuditEvent>>(`/api/v1/audit/events${qs ? `?${qs}` : ''}`)
  },
  get: (eventId: string) => api<AuditEvent>(`/api/v1/audit/events/${enc(eventId)}`),
}
