/** Longest query the API accepts. */
export const MAX_QUERY_LENGTH = 200

/** The query as it will be sent: trimmed, inner whitespace collapsed, capped. Empty means "don't search". */
export function normalizeQuery(raw: unknown): string {
  if (typeof raw !== 'string') return ''
  return raw.trim().replace(/\s+/g, ' ').slice(0, MAX_QUERY_LENGTH)
}

/** Whether a query has anything the server can search for (letters or digits). */
export const isSearchable = (q: string): boolean => /[\p{L}\p{N}]/u.test(q)
