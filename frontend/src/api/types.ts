// Shapes returned by the services (see each service's README / Swagger UI).

export type AccessLevel = 'READER' | 'EDITOR' | 'OWNER' | 'ADMIN'
export type DocumentType = 'MARKDOWN' | 'JSON' | 'YAML' | 'XML' | 'MERMAID'
export type ShareRole = 'EDITOR' | 'READER'
export type CommentType = 'BUG' | 'CONFLICT' | 'DOUBT' | 'SUGGESTION'

export interface User {
  userId: string
  email: string
  username: string
  role: 'ADMIN' | 'USER'
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: User
}

export interface UserSummary {
  userId: string
  username: string
}

export interface DocumentSummary {
  documentId: string
  title: string
  type: DocumentType
  ownerId: string
  myAccess: AccessLevel
  currentVersion: number
  createdAt: string
  updatedAt: string
}

export interface DocumentDetail extends DocumentSummary {
  content: string
  revision: number
  contentUpdatedBy: string | null
  contentUpdatedAt: string | null
}

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/** A piece of a search snippet; `match` pieces are the words that matched. Plain text, never HTML. */
export interface SnippetPart {
  text: string
  match: boolean
}

/** One search hit (document-service). */
export interface SearchResult {
  documentId: string
  title: string
  type: DocumentType
  myAccess: AccessLevel
  updatedAt: string
  snippet: SnippetPart[]
}

/** One entry of the audit trail (audit-service). `data` is the event's data minus email and comment text. */
export interface AuditEvent {
  eventId: string
  type: string
  version: number
  occurredAt: string
  recordedAt: string
  actorId: string | null
  documentId: string | null
  userId: string | null
  data: Record<string, unknown>
}

/** Filters of the audit list; empty ones are left out. `from`/`to` are ISO-8601 instants. */
export interface AuditQuery {
  type?: string
  actorId?: string
  documentId?: string
  userId?: string
  from?: string
  to?: string
  page?: number
  size?: number
}

export type NotificationType = 'DOCUMENT_SHARED' | 'COMMENT_ADDED' | 'COMMENT_REPLY' | 'MENTION'

/** One in-app notification (notification-service). */
export interface AppNotification {
  notificationId: string
  type: NotificationType
  actorId: string | null
  actorName: string | null
  documentId: string | null
  documentTitle: string | null
  commentId: string | null
  excerpt: string | null
  createdAt: string
  read: boolean
}

export interface MarkReadResult {
  marked: number
  unread: number
}

export interface Collaborator {
  userId: string
  access: AccessLevel
  grantedBy: string
  grantedAt: string
}

export interface VersionSummary {
  versionNumber: number
  title: string
  changeSummary: string | null
  publishedBy: string
  publishedAt: string
  contentHash: string
}

export interface Version extends VersionSummary {
  content: string
}

export interface CommentNode {
  commentId: string
  parentId: string | null
  commenterId: string
  type: CommentType
  text: string
  deleted: boolean
  edited: boolean
  createdAt: string
  replies: CommentNode[]
}

export const canEdit = (access: AccessLevel): boolean => access !== 'READER'
