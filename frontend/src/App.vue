<script setup lang="ts">
import { useRouter } from 'vue-router'
import { session, signOut } from './auth/session'

const router = useRouter()

function logout() {
  signOut()
  void router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <RouterLink to="/documents" class="brand">Doc-u-lab</RouterLink>
    <nav v-if="session.user" class="topbar-right">
      <span class="muted" data-test="whoami">{{ session.user.username }}</span>
      <button class="link" type="button" @click="logout">Sign out</button>
    </nav>
  </header>
  <main class="page">
    <RouterView />
  </main>
</template>
