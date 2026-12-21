<script setup lang="ts">
import { nextTick, ref } from 'vue'
import type { DocumentDetail } from '../../api/types'
import { UiButton, UiTag } from '../../shared/ui'
import { accessLabel, typeColor, typeLabel } from '../documents/documentTypes'

const props = defineProps<{ doc: DocumentDetail; canEdit: boolean; isOwner: boolean }>()
const emit = defineEmits<{ rename: [title: string, done: (ok: boolean) => void]; download: []; remove: [] }>()

const editing = ref(false)
const title = ref('')
const input = ref<HTMLInputElement | null>(null)

async function startRename() {
  title.value = props.doc.title
  editing.value = true
  await nextTick()
  input.value?.select()
}

function save() {
  emit('rename', title.value, (ok) => {
    if (ok) editing.value = false
  })
}
</script>

<template>
  <header class="head">
    <nav class="crumbs mono" aria-label="Breadcrumb">
      <RouterLink to="/documents">Notebook</RouterLink> <span aria-hidden="true">/</span>
      <span>{{ typeLabel(doc.type) }}</span>
    </nav>
    <div class="title-row">
      <form v-if="editing" class="rename" @submit.prevent="save" @keydown.esc="editing = false">
        <label class="sr-only" for="doc-title">Title</label>
        <input id="doc-title" ref="input" v-model="title" name="doc-title" maxlength="255" required />
        <UiButton type="submit" variant="primary" size="sm">Save</UiButton>
        <UiButton variant="ghost" size="sm" @click="editing = false">Cancel</UiButton>
      </form>
      <h1 v-else data-test="doc-title">{{ doc.title }}</h1>
    </div>
    <div class="meta">
      <UiTag :color="typeColor(doc.type)">{{ typeLabel(doc.type) }}</UiTag>
      <UiTag>{{ accessLabel(doc.myAccess) }}</UiTag>
      <span class="actions">
        <UiButton v-if="!editing && canEdit" variant="ghost" size="sm" @click="startRename">Rename</UiButton>
        <UiButton variant="ghost" size="sm" @click="$emit('download')">Download</UiButton>
        <UiButton v-if="isOwner" variant="danger" size="sm" @click="$emit('remove')">Delete</UiButton>
      </span>
    </div>
  </header>
</template>

<style scoped>
.head { display: flex; flex-direction: column; gap: 0.55rem; }
.crumbs { display: flex; gap: 0.45rem; font-size: 0.72rem; letter-spacing: 0.1em; text-transform: uppercase; color: var(--muted); }
.crumbs a { color: var(--accent-ink); text-decoration: none; }
.crumbs a:hover { text-decoration: underline; }
.title-row h1 { overflow-wrap: anywhere; }
.rename { display: flex; gap: 0.4rem; align-items: center; flex-wrap: wrap; }
.rename input { flex: 1 1 18rem; font: 540 1.4rem/1.2 var(--font-display); }
.meta { display: flex; flex-wrap: wrap; align-items: center; gap: 0.4rem; }
.actions { display: flex; gap: 0.15rem; margin-left: 0.4rem; }
</style>
