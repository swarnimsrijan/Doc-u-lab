import { reactive } from 'vue'
import { users } from '../../api/client'

const cache = reactive(new Map<string, string>())

/** Resolves user ids to usernames (cached; unknown ids show a short id). */
export function usernames() {
  return {
    of: (id: string) => cache.get(id) ?? id.slice(0, 8),
    async resolve(ids: string[]) {
      const missing = [...new Set(ids)].filter((id) => !cache.has(id))
      await Promise.all(
        missing.map(async (id) => {
          try {
            cache.set(id, (await users.get(id)).username)
          } catch {
            cache.set(id, 'unknown user')
          }
        }),
      )
    },
  }
}
