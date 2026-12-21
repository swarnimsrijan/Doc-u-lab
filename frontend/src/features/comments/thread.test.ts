import { describe, expect, it } from 'vitest'
import type { CommentNode } from '../../api/types'
import { authorIds, commentType, flatten } from './thread'

const node = (id: string, by: string, replies: CommentNode[] = []): CommentNode => ({
  commentId: id, parentId: null, commenterId: by, type: 'DOUBT', text: id,
  deleted: false, edited: false, createdAt: '2026-12-21T00:00:00Z', replies,
})

describe('comment thread', () => {
  const thread = [node('a', 'u1', [node('a1', 'u2', [node('a1x', 'u1')])]), node('b', 'u3')]

  it('flattens depth-first with depth', () => {
    expect(flatten(thread).map(({ node: n, depth }) => `${n.commentId}:${depth}`)).toEqual(['a:0', 'a1:1', 'a1x:2', 'b:0'])
  })

  it('collects every author, replies included', () => {
    expect(authorIds(thread)).toEqual(['u1', 'u2', 'u1', 'u3'])
  })

  it('labels comment types', () => {
    expect(commentType('DOUBT').label).toBe('Question')
    expect(commentType('BUG').label).toBe('Bug')
  })
})
