import type { CommentNode, CommentType } from '../../api/types'

export const COMMENT_TYPES: { id: CommentType; label: string; color: string }[] = [
  { id: 'SUGGESTION', label: 'Suggestion', color: 'var(--live)' },
  { id: 'DOUBT', label: 'Question', color: 'var(--type-xml)' },
  { id: 'BUG', label: 'Bug', color: 'var(--danger)' },
  { id: 'CONFLICT', label: 'Conflict', color: 'var(--warn)' },
]

export const commentType = (type: CommentType) => COMMENT_TYPES.find((t) => t.id === type) ?? COMMENT_TYPES[0]!

/** Everyone who wrote in the thread, replies included (for resolving usernames). */
export function authorIds(nodes: CommentNode[]): string[] {
  return nodes.flatMap((n) => [n.commenterId, ...authorIds(n.replies)])
}

/** The thread depth-first with each comment's depth, so the list can be rendered flat. */
export function flatten(nodes: CommentNode[], depth = 0): { node: CommentNode; depth: number }[] {
  return nodes.flatMap((node) => [{ node, depth }, ...flatten(node.replies, depth + 1)])
}

/** Deep threads stop indenting after this many levels, so narrow sidebars stay readable. */
export const MAX_INDENT = 4
