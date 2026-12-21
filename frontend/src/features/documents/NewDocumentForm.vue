<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { documents } from '../../api/client'
import type { DocumentType } from '../../api/types'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton } from '../../shared/ui'
import { DOCUMENT_TYPES } from './documentTypes'

const router = useRouter()
const title = ref('')
const type = ref<DocumentType>('MARKDOWN')
const { busy, error, run } = useAction()

async function create() {
  const doc = await run(() => documents.create(type.value, title.value.trim() || undefined), 'Could not create the document.')
  if (doc) await router.push(`/documents/${doc.documentId}`)
}
</script>

<template>
  <form class="composer" data-test="new-document" @submit.prevent="create">
    <label class="sr-only" for="new-doc-title">Title</label>
    <input id="new-doc-title" v-model="title" name="title" maxlength="255"
           placeholder="Untitled — leave empty and we'll pick a meme name" />
    <label class="sr-only" for="new-doc-type">Type</label>
    <select id="new-doc-type" v-model="type" name="type">
      <option v-for="t in DOCUMENT_TYPES" :key="t.id" :value="t.id">{{ t.label }}</option>
    </select>
    <UiButton type="submit" variant="primary" :busy="busy">New document</UiButton>
  </form>
  <UiAlert v-if="error">{{ error }}</UiAlert>
</template>

<style scoped>
.composer {
  display: flex; gap: 0.5rem; align-items: stretch; flex-wrap: wrap;
  padding: 0.45rem; background: var(--sheet); border: 1px solid var(--rule);
  border-radius: var(--radius-lg); box-shadow: var(--shadow-sheet);
}
.composer input { flex: 1 1 18rem; border-color: transparent; background: transparent; }
.composer select { flex: 0 0 auto; }
</style>
