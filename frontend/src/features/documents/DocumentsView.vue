<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { documents } from '../../api/client'
import type { DocumentSummary } from '../../api/types'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiEmpty } from '../../shared/ui'
import DocumentCard from './DocumentCard.vue'
import NewDocumentForm from './NewDocumentForm.vue'

const list = ref<DocumentSummary[] | null>(null)
const { error, run } = useAction()

onMounted(async () => {
  list.value = (await run(async () => (await documents.list()).content, 'Could not load documents.')) ?? []
})
</script>

<template>
  <section class="documents">
    <header class="head rise">
      <p class="kicker mono">Notebook</p>
      <h1>Your documents</h1>
    </header>
    <div class="rise" style="--i: 1"><NewDocumentForm /></div>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <p v-if="list === null" class="muted">Loading…</p>
    <UiEmpty v-else-if="list.length === 0">Nothing here yet. Start a document above, or ask someone to share one.</UiEmpty>
    <ul v-else class="grid" data-test="documents">
      <li v-for="(d, i) in list" :key="d.documentId" class="rise" :style="{ '--i': Math.min(i, 12) + 2 }">
        <DocumentCard :doc="d" />
      </li>
    </ul>
  </section>
</template>

<style scoped>
.documents { display: flex; flex-direction: column; gap: 1.25rem; }
.kicker { font-size: 0.72rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--accent-ink); margin-bottom: 0.3rem; }
.grid {
  list-style: none; margin: 0.5rem 0 0; padding: 0;
  display: grid; gap: 1rem; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
}
.grid > li { display: grid; }
</style>
