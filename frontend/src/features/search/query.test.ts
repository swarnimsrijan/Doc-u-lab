import { describe, expect, it } from 'vitest'
import { MAX_QUERY_LENGTH, isSearchable, normalizeQuery } from './query'

describe('normalizeQuery', () => {
  it('trims, collapses spaces and caps the length', () => {
    expect(normalizeQuery('  quarterly \n  plan ')).toBe('quarterly plan')
    expect(normalizeQuery('x'.repeat(500))).toHaveLength(MAX_QUERY_LENGTH)
  })

  it('treats non-strings (e.g. repeated query params) as empty', () => {
    expect(normalizeQuery(['a', 'b'])).toBe('')
    expect(normalizeQuery(undefined)).toBe('')
  })
})

describe('isSearchable', () => {
  it('needs a letter or digit in any language', () => {
    expect(isSearchable('café')).toBe(true)
    expect(isSearchable('v2')).toBe(true)
    expect(isSearchable('&|!:*')).toBe(false)
    expect(isSearchable('')).toBe(false)
  })
})
