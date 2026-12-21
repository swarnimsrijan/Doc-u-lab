import { ref } from 'vue'
import { errorMessage, type ErrorOverrides } from './errors'

/**
 * Runs user-triggered async work (submit, delete, …) with a `busy` flag and an `error` message,
 * so components don't each repeat the same try/catch/finally.
 */
export function useAction() {
  const busy = ref(false)
  const error = ref<string | null>(null)

  /** Resolves to the action's result, or `undefined` when it failed (the message is in `error`). */
  async function run<T>(action: () => Promise<T>, fallback = 'Something went wrong.', overrides?: ErrorOverrides) {
    error.value = null
    busy.value = true
    try {
      return await action()
    } catch (e) {
      error.value = errorMessage(e, fallback, overrides)
      return undefined
    } finally {
      busy.value = false
    }
  }

  return { busy, error, run }
}
