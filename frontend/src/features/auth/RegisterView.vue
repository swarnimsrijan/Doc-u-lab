<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { auth } from '../../api/client'
import { claimDeviceCopies } from '../../auth/deviceCopies'
import { signIn } from '../../auth/session'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiField } from '../../shared/ui'
import AuthLayout from './AuthLayout.vue'

const router = useRouter()
const email = ref('')
const username = ref('')
const password = ref('')
const { busy, error, run } = useAction()

async function submit() {
  const registered = await run(async () => {
    const result = await auth.register(email.value.trim(), username.value.trim(), password.value)
    signIn(result)
    await claimDeviceCopies(result.user.userId)
    return true
  }, 'Could not reach the server.')
  if (registered) await router.push('/documents')
}
</script>

<template>
  <AuthLayout title="Create an account" @submit="submit">
    <UiField label="Email">
      <input v-model="email" name="email" type="email" autocomplete="email" required />
    </UiField>
    <UiField label="Username">
      <input v-model="username" name="username" autocomplete="username" required />
    </UiField>
    <UiField label="Password" hint="At least 8 characters.">
      <input v-model="password" name="password" type="password" autocomplete="new-password" minlength="8" required />
    </UiField>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <UiButton type="submit" variant="primary" :busy="busy">Create account</UiButton>
    <template #footer>Already have one? <RouterLink to="/login">Sign in</RouterLink></template>
  </AuthLayout>
</template>
