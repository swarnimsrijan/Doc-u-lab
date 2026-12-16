<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { auth } from '../api/client'
import { ApiError } from '../api/http'
import { signIn } from '../auth/session'

const router = useRouter()
const email = ref('')
const username = ref('')
const password = ref('')
const error = ref<string | null>(null)
const busy = ref(false)

async function submit() {
  error.value = null
  busy.value = true
  try {
    signIn(await auth.register(email.value.trim(), username.value.trim(), password.value))
    await router.push('/documents')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Could not reach the server.'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <form class="card narrow" @submit.prevent="submit">
    <h1>Create an account</h1>
    <label>Email <input v-model="email" name="email" type="email" autocomplete="email" required /></label>
    <label>Username <input v-model="username" name="username" autocomplete="username" required /></label>
    <label>Password <input v-model="password" name="password" type="password" autocomplete="new-password" minlength="8" required /></label>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <button type="submit" :disabled="busy">Create account</button>
    <p class="muted">Already have one? <RouterLink to="/login">Sign in</RouterLink></p>
  </form>
</template>
