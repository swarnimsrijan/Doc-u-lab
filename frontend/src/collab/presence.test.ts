import { describe, expect, it } from 'vitest'
import { colorFor, peersFrom } from './presence'

describe('presence', () => {
  it('gives each user a stable colour', () => {
    expect(colorFor('user-1')).toBe(colorFor('user-1'))
    expect(colorFor('user-1')).toMatch(/^hsl\(\d+ 65% 42%\)$/)
  })

  it('lists other people only, sorted, ignoring states without a user', () => {
    const states = new Map<number, Record<string, unknown>>([
      [1, { user: { name: 'me', color: '#111' } }],
      [2, { user: { name: 'zoe', color: '#222' } }],
      [3, { user: { name: 'bob', color: '#333' } }],
      [4, { cursor: {} }],
    ])
    expect(peersFrom(states, 1).map((p) => p.name)).toEqual(['bob', 'zoe'])
  })
})
