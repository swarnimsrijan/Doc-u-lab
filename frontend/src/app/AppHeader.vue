<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { forgetDeviceCopies, hasUnsyncedEdits } from '../auth/deviceCopies'
import { session, signOut } from '../auth/session'
import { colorFor } from '../collab/presence'
import { UiAvatar, UiButton } from '../shared/ui'
import NotificationBell from '../features/notifications/NotificationBell.vue'
import SearchBar from '../features/search/SearchBar.vue'

const router = useRouter()
const me = computed(() => session.user)

async function logout() {
  const userId = me.value?.userId
  if (userId && (await hasUnsyncedEdits(userId)) && !confirm(
    "Some of your edits or comments haven't reached the server yet (you may be offline). " +
    'Signing out deletes them from this device. Sign out anyway?')) return
  if (userId) await forgetDeviceCopies(userId)
  signOut()
  void router.push('/login')
}
</script>

<template>
  <header class="header">
    <RouterLink to="/documents" class="brand" aria-label="Doc-u-lab, your documents">
      <svg class="flask" viewBox="0 0 24 24" aria-hidden="true">
        <path d="M9 3h6M10 3v6.2L4.6 18.4A1.8 1.8 0 0 0 6.2 21h11.6a1.8 1.8 0 0 0 1.6-2.6L14 9.2V3" />
        <path class="fill" d="M7.2 15h9.6l2 3.6a.9.9 0 0 1-.8 1.4H6a.9.9 0 0 1-.8-1.4z" />
      </svg>
      <span class="word">Doc<span class="dash">-u-</span>lab</span>
    </RouterLink>
    <SearchBar v-if="me" />
    <nav v-if="me" class="user" aria-label="Account">
      <RouterLink v-if="me.role === 'ADMIN'" to="/admin/audit" class="admin mono" data-test="nav-audit">Audit</RouterLink>
      <NotificationBell :key="me.userId" />
      <UiAvatar :name="me.username" :color="colorFor(me.userId)" size="sm" />
      <span class="name" data-test="whoami">{{ me.username }}</span>
      <UiButton variant="ghost" size="sm" @click="logout">Sign out</UiButton>
    </nav>
  </header>
</template>

<style scoped>
.header {
  position: sticky; top: 0; z-index: 10;
  display: flex; justify-content: space-between; align-items: center;
  padding: 0.65rem clamp(1rem, 3vw, 2rem);
  background: color-mix(in srgb, var(--paper) 88%, transparent);
  backdrop-filter: blur(6px);
  border-bottom: 1px solid var(--rule);
}
.brand { display: inline-flex; align-items: center; gap: 0.5rem; color: var(--ink); text-decoration: none; }
.flask { width: 1.4rem; height: 1.4rem; fill: none; stroke: var(--ink); stroke-width: 1.6; stroke-linecap: round; stroke-linejoin: round; }
.flask .fill { fill: var(--accent); stroke: none; }
.word { font: italic 600 1.3rem/1 var(--font-display); letter-spacing: -0.01em; }
.dash { color: var(--accent); }
.user { display: flex; align-items: center; gap: 0.55rem; }
.admin { font-size: 0.75rem; color: var(--ink-soft); text-decoration: none; padding: 0.3rem 0.45rem; border: 1px solid var(--rule); border-radius: var(--radius-sm); }
.admin.router-link-active, .admin:hover { color: var(--accent-ink); border-color: var(--accent); }
.name { font: 500 0.8rem/1 var(--font-mono); color: var(--ink-soft); }
</style>
