<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { MAX_QUERY_LENGTH, normalizeQuery } from './query'

const route = useRoute()
const router = useRouter()
const text = ref('')

// Keep the box in step with the results page (back/forward, links).
watch(() => route.query.q, (q) => { if (route.path === '/search') text.value = normalizeQuery(q) }, { immediate: true })

function submit() {
  const q = normalizeQuery(text.value)
  if (q) void router.push({ path: '/search', query: { q } })
}
</script>

<template>
  <form class="search" role="search" data-test="search-form" @submit.prevent="submit">
    <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="6.5" /><path d="m16 16 4.5 4.5" /></svg>
    <input v-model="text" type="search" name="q" :maxlength="MAX_QUERY_LENGTH" placeholder="Search your documents"
      aria-label="Search your documents" data-test="search-input" />
  </form>
</template>

<style scoped>
.search { position: relative; flex: 1; max-width: 26rem; margin: 0 1rem; }
.icon { position: absolute; left: 0.6rem; top: 50%; width: 1rem; height: 1rem; transform: translateY(-50%);
  fill: none; stroke: var(--muted); stroke-width: 1.8; stroke-linecap: round; pointer-events: none; }
input { width: 100%; padding-left: 2rem; }
@media (max-width: 640px) { .search { margin: 0 0.5rem; } }
</style>
