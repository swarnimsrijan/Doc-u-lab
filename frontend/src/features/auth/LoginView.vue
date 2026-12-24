<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { auth } from '../../api/client'
import { claimDeviceCopies } from '../../auth/deviceCopies'
import { signIn } from '../../auth/session'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiField } from '../../shared/ui'
import AuthLayout from './AuthLayout.vue'
import { safeNextPath } from './nextPath'

const route = useRoute()
const router = useRouter()
const identifier = ref('')
const password = ref('')
const { busy, error, run } = useAction()

async function submit() {
  const signedIn = await run(async () => {
    const result = await auth.login(identifier.value.trim(), password.value)
    signIn(result)
    await claimDeviceCopies(result.user.userId)
    return true
  }, 'Could not reach the server.')
  password.value = ''
  if (signedIn) await router.push(safeNextPath(route.query.next))
}
</script>

<template>
  <AuthLayout title="Sign in" @submit="submit">
    <UiField label="Email or username">
      <input v-model="identifier" name="identifier" autocomplete="username" required />
    </UiField>
    <UiField label="Password">
      <input v-model="password" name="password" type="password" autocomplete="current-password" required />
    </UiField>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <UiButton type="submit" variant="primary" :busy="busy">Sign in</UiButton>
    <template #footer>No account? <RouterLink to="/register">Create one</RouterLink></template>
  </AuthLayout>
</template>
