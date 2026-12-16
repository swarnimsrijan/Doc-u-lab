<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { documents } from '../api/client'
import { ApiError } from '../api/http'
import type { DocumentSummary, DocumentType } from '../api/types'

const router = useRouter()
const list = ref<DocumentSummary[]>([])
const loading = ref(true)
const error = ref<string | null>(null)
const title = ref('')
const type = ref<DocumentType>('MARKDOWN')
const types: DocumentType[] = ['MARKDOWN', 'JSON', 'YAML', 'XML', 'MERMAID']

async function load() {
  loading.value = true
  try {
    list.value = (await documents.list()).content
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Could not load documents.'
  } finally {
    loading.value = false
  }
}

async function create() {
  error.value = null
  try {
    const doc = await documents.create(type.value, title.value.trim() || undefined)
    await router.push(`/documents/${doc.documentId}`)
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Could not create the document.'
  }
}

const when = (iso: string) => new Date(iso).toLocaleString()

onMounted(load)
</script>

<template>
  <section class="card">
    <h1>Documents</h1>
    <form class="row" @submit.prevent="create">
      <input v-model="title" name="title" placeholder="Title (optional; you'll get a meme name)" maxlength="255" />
      <select v-model="type" name="type" aria-label="Type">
        <option v-for="t in types" :key="t" :value="t">{{ t }}</option>
      </select>
      <button type="submit">New document</button>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loading" class="muted">Loading…</p>
    <p v-else-if="list.length === 0" class="muted">No documents yet.</p>
    <table v-else class="table" data-test="documents">
      <thead>
        <tr><th>Title</th><th>Type</th><th>Access</th><th>Version</th><th>Updated</th></tr>
      </thead>
      <tbody>
        <tr v-for="d in list" :key="d.documentId">
          <td><RouterLink :to="`/documents/${d.documentId}`">{{ d.title }}</RouterLink></td>
          <td>{{ d.type }}</td>
          <td><span class="badge">{{ d.myAccess }}</span></td>
          <td>{{ d.currentVersion || '—' }}</td>
          <td class="muted">{{ when(d.updatedAt) }}</td>
        </tr>
      </tbody>
    </table>
  </section>
</template>
