<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { documents } from '../../api/client'
import type { Page, SearchResult } from '../../api/types'
import { formatDateTime, formatRelative } from '../../shared/format'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiEmpty, UiTag } from '../../shared/ui'
import { accessLabel, typeColor, typeLabel } from '../documents/documentTypes'
import { isSearchable, normalizeQuery } from './query'

const PAGE_SIZE = 20

const route = useRoute()
const query = computed(() => normalizeQuery(route.query.q))
const results = ref<Page<SearchResult> | null>(null)
const { error, busy, run } = useAction()
let latest = 0

async function search(page: number) {
  const request = ++latest
  const q = query.value
  if (!isSearchable(q)) {
    results.value = { content: [], page: 0, size: PAGE_SIZE, totalElements: 0, totalPages: 0 }
    return
  }
  if (page === 0) results.value = null
  const found = await run(() => documents.search(q, page, PAGE_SIZE), 'Search failed.')
  if (request !== latest || !found) return
  // "More" appends, so the list grows instead of jumping.
  results.value = page === 0 || !results.value ? found : { ...found, content: [...results.value.content, ...found.content] }
}

watch(query, () => search(0), { immediate: true })

const more = computed(() => !!results.value && results.value.page + 1 < results.value.totalPages)
</script>

<template>
  <section class="search-page">
    <header class="head rise">
      <p class="kicker mono">Search</p>
      <h1 v-if="query">Results for “{{ query }}”</h1>
      <h1 v-else>Search</h1>
      <p v-if="results && query" class="muted" data-test="search-count">
        {{ results.totalElements === 1 ? '1 document' : `${results.totalElements} documents` }}
      </p>
    </header>

    <UiAlert v-if="error">{{ error }}</UiAlert>
    <UiEmpty v-if="!query">Type in the search box above. Every word must appear in a document's title or text.</UiEmpty>
    <p v-else-if="!results && !error" class="muted">Searching…</p>
    <UiEmpty v-else-if="results && results.content.length === 0">
      Nothing found. Try fewer or shorter words; accents count (“cafe” won't find “café”).
    </UiEmpty>
    <ol v-else-if="results" class="results" data-test="search-results">
      <li v-for="r in results.content" :key="r.documentId" class="result">
        <RouterLink :to="`/documents/${r.documentId}`" class="title">{{ r.title }}</RouterLink>
        <p class="snippet" data-test="search-snippet">
          <template v-for="(part, i) in r.snippet" :key="i">
            <mark v-if="part.match">{{ part.text }}</mark><template v-else>{{ part.text }}</template>
          </template>
        </p>
        <span class="meta">
          <UiTag :color="typeColor(r.type)">{{ typeLabel(r.type) }}</UiTag>
          <UiTag>{{ accessLabel(r.myAccess) }}</UiTag>
          <time class="muted" :datetime="r.updatedAt" :title="formatDateTime(r.updatedAt)">Edited {{ formatRelative(r.updatedAt) }}</time>
        </span>
      </li>
    </ol>
    <UiButton v-if="more && results" :busy="busy" class="more" @click="search(results.page + 1)">More results</UiButton>
  </section>
</template>

<style scoped>
.search-page { display: flex; flex-direction: column; gap: 1.25rem; }
.kicker { font-size: 0.72rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--accent-ink); margin-bottom: 0.3rem; }
.results { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.75rem; }
.result {
  display: flex; flex-direction: column; gap: 0.45rem; padding: 0.9rem 1.1rem;
  background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius);
}
.title { font: 600 1.05rem/1.3 var(--font-display); color: var(--ink); text-decoration: none; }
.title:hover { color: var(--accent-ink); }
.snippet { margin: 0; color: var(--ink-soft); font-size: 0.9rem; line-height: 1.5; overflow-wrap: anywhere; }
mark { background: color-mix(in srgb, var(--accent) 28%, transparent); color: inherit; border-radius: 2px; padding: 0 1px; }
.meta { display: flex; gap: 0.5rem; align-items: center; flex-wrap: wrap; font-size: 0.78rem; }
.more { align-self: center; }
</style>
