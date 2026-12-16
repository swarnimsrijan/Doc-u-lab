/** A stable, readable colour per user id, so each person's cursor keeps its colour. */
export function colorFor(id: string): string {
  let hash = 0
  for (let i = 0; i < id.length; i++) {
    hash = (hash * 31 + id.charCodeAt(i)) | 0
  }
  const hue = Math.abs(hash) % 360
  return `hsl(${hue} 65% 42%)`
}

export interface Peer {
  clientId: number
  name: string
  color: string
}

/** Distinct people in an awareness state map, excluding this client. */
export function peersFrom(states: Map<number, Record<string, unknown>>, selfClientId: number): Peer[] {
  const peers: Peer[] = []
  for (const [clientId, state] of states) {
    const user = state.user as { name?: unknown; color?: unknown } | undefined
    if (clientId === selfClientId || !user || typeof user.name !== 'string') continue
    peers.push({ clientId, name: user.name, color: typeof user.color === 'string' ? user.color : '#666' })
  }
  return peers.sort((a, b) => a.name.localeCompare(b.name))
}
