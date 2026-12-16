<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { auth } from '../api/client'
import { ApiError } from '../api/http'
import { signIn } from '../auth/session'

const route = useRoute()
const router = useRouter()
const identifier = ref('')
const password = ref('')
const error = ref<string | null>(null)
const busy = ref(false)

/** Only follow same-app paths after login (no open redirects). */
function nextPath(): string {
  const next = route.query.next
  return typeof next === 'string' && next.startsWith('/') && !next.startsWith('//') ? next : '/documents'
}

async function submit() {
  error.value = null
  busy.value = true
  try {
    signIn(await auth.login(identifier.value.trim(), password.value))
    await router.push(nextPath())
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Could not reach the server.'
  } finally {
    busy.value = false
    password.value = ''
  }
}
</script>

<template>
  <form class="card narrow" @submit.prevent="submit">
    <h1>Sign in</h1>
    <label>Email or username <input v-model="identifier" name="identifier" autocomplete="username" required /></label>
    <label>Password <input v-model="password" name="password" type="password" autocomplete="current-password" required /></label>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <button type="submit" :disabled="busy">Sign in</button>
    <p class="muted">No account? <RouterLink to="/register">Create one</RouterLink></p>
  </form>
</template>
