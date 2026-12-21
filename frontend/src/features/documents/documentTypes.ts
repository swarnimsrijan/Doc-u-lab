import type { AccessLevel, DocumentType } from '../../api/types'

export const DOCUMENT_TYPES: { id: DocumentType; label: string }[] = [
  { id: 'MARKDOWN', label: 'Markdown' },
  { id: 'JSON', label: 'JSON' },
  { id: 'YAML', label: 'YAML' },
  { id: 'XML', label: 'XML' },
  { id: 'MERMAID', label: 'Mermaid' },
]

/** Each type has its own spine colour (a CSS variable from tokens.css). */
export const typeColor = (type: DocumentType): string => `var(--type-${type.toLowerCase()})`

export const typeLabel = (type: DocumentType): string => DOCUMENT_TYPES.find((t) => t.id === type)?.label ?? type

const ACCESS_LABELS: Record<AccessLevel, string> = {
  READER: 'Reader',
  EDITOR: 'Editor',
  OWNER: 'Owner',
  ADMIN: 'Admin',
}
export const accessLabel = (access: AccessLevel): string => ACCESS_LABELS[access]

export const isOwnerOrAdmin = (access: AccessLevel | undefined): boolean => access === 'OWNER' || access === 'ADMIN'
