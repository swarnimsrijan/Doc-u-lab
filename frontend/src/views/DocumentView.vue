<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import CollabEditor from '../components/CollabEditor.vue'
import SharePanel from '../components/SharePanel.vue'
import VersionsPanel from '../components/VersionsPanel.vue'
import CommentsPanel from '../components/CommentsPanel.vue'
import { documents } from '../api/client'
import { ApiError } from '../api/http'
import type { DocumentDetail } from '../api/types'
import { session } from '../auth/session'
import { colorFor, type Peer } from '../collab/presence'
import type { ConnectionState, SaveState } from '../collab/CollabClient'

const props = defineProps<{ id: string }>()
const router = useRouter()

const doc = ref<DocumentDetail | null>(null)
const error = ref<string | null>(null)
const connection = ref<ConnectionState>('connecting')
const save = ref<SaveState>({ kind: 'saved', revision: null })
const canEdit = ref(false)
const peers = ref<Peer[]>([])
const notice = ref<string | null>(null)
const closedReason = ref<string | null>(null)
const tab = ref<'comments' | 'versions' | 'share'>('comments')
const editingTitle = ref(false)
const title = ref('')
const editor = ref<InstanceType<typeof CollabEditor> | null>(null)

const isOwner = computed(() => doc.value?.myAccess === 'OWNER' || doc.value?.myAccess === 'ADMIN')
const me = computed(() => ({
  name: session.user?.username ?? 'me',
  color: colorFor(session.user?.userId ?? 'me'),
}))

const saveLabel = computed(() => {
  if (!canEdit.value) return 'Read only'
  switch (save.value.kind) {
    case 'saved':
      return 'All changes saved'
    case 'pending':
      return 'Saving…'
    case 'retrying':
      return 'Retrying save…'
    case 'rejected':
      return `Not saved: ${save.value.message}`
  }
  return ''
})

onMounted(async () => {
  try {
    doc.value = await documents.get(props.id)
    title.value = doc.value.title
  } catch (e) {
    error.value = e instanceof ApiError && e.status === 404 ? 'Document not found.' : 'Could not load the document.'
  }
})

function onClosed(code: number) {
  closedReason.value = code === 4404 || code === 4403
    ? 'You no longer have access to this document.'
    : code === 4401 ? 'Your session expired. Sign in again.' : 'The live session ended. Reload to reconnect.'
}

async function rename() {
  if (!doc.value || !title.value.trim()) return
  try {
    doc.value = { ...doc.value, ...(await documents.rename(doc.value.documentId, title.value.trim())) }
    editingTitle.value = false
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Rename failed.'
  }
}

async function downloadFile() {
  if (!doc.value) return
  await editor.value?.whenSaved()
  const { blob, filename } = await documents.download(doc.value.documentId)
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

async function remove() {
  if (!doc.value || !confirm(`Delete "${doc.value.title}"? This can't be undone from the UI.`)) return
  await documents.remove(doc.value.documentId)
  await router.push('/documents')
}

function restore(content: string, version: number) {
  editor.value?.replaceText(content)
  notice.value = `Restored v${version} into the editor for everyone.`
}

const beforePublish = async () => (editor.value ? editor.value.whenSaved() : true)
</script>

<template>
  <p v-if="error" class="error card" role="alert">{{ error }}</p>
  <div v-else-if="doc" class="doc-layout">
    <section class="card doc-main">
      <div class="row between">
        <div class="row">
          <template v-if="editingTitle">
            <input v-model="title" name="doc-title" maxlength="255" @keyup.enter="rename" />
            <button type="button" @click="rename">Save</button>
            <button class="link" type="button" @click="editingTitle = false">Cancel</button>
          </template>
          <h1 v-else data-test="doc-title">{{ doc.title }}</h1>
          <button v-if="!editingTitle && canEdit" class="link" type="button" @click="editingTitle = true">Rename</button>
          <span class="badge">{{ doc.type }}</span>
        </div>
        <div class="row">
          <span v-for="p in peers" :key="p.clientId" class="avatar" :style="{ background: p.color }" :title="p.name">{{ p.name.slice(0, 2) }}</span>
          <span :class="['status', connection]" data-test="connection">{{ connection }}</span>
        </div>
      </div>
      <div class="row between small">
        <span :class="save.kind === 'rejected' ? 'error' : 'muted'" data-test="save-status">{{ saveLabel }}</span>
        <span class="row">
          <button class="link" type="button" @click="downloadFile">Download</button>
          <button v-if="isOwner" class="link danger" type="button" @click="remove">Delete</button>
        </span>
      </div>
      <p v-if="notice" class="notice" role="status">{{ notice }} <button class="link" type="button" @click="notice = null">Dismiss</button></p>
      <p v-if="closedReason" class="error" role="alert">{{ closedReason }}</p>
      <CollabEditor
        ref="editor"
        :document-id="doc.documentId"
        :type="doc.type"
        :user="me"
        @connection="connection = $event"
        @save="save = $event"
        @access="canEdit = $event"
        @peers="peers = $event"
        @notice="notice = $event"
        @closed="onClosed"
      />
    </section>
    <aside class="card doc-side">
      <nav class="tabs">
        <button :class="{ active: tab === 'comments' }" type="button" @click="tab = 'comments'">Comments</button>
        <button :class="{ active: tab === 'versions' }" type="button" @click="tab = 'versions'">Versions</button>
        <button v-if="isOwner" :class="{ active: tab === 'share' }" type="button" @click="tab = 'share'">Share</button>
      </nav>
      <CommentsPanel v-if="tab === 'comments'" :document-id="doc.documentId" />
      <VersionsPanel v-else-if="tab === 'versions'" :document-id="doc.documentId" :can-edit="canEdit"
                     :before-publish="beforePublish" @restore="restore" />
      <SharePanel v-else-if="tab === 'share' && isOwner" :document-id="doc.documentId" />
    </aside>
  </div>
  <p v-else class="muted">Loading…</p>
</template>
