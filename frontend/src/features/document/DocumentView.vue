<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { session } from '../../auth/session'
import type { ConnectionState, SaveState } from '../../collab/CollabClient'
import type { OfflineDraft } from '../../collab/offlineStore'
import { colorFor, type Peer } from '../../collab/presence'
import { UiAlert } from '../../shared/ui'
import CollabEditor from '../editor/CollabEditor.vue'
import DocumentHeader from './DocumentHeader.vue'
import DocumentSidebar from './DocumentSidebar.vue'
import DraftBanner from './DraftBanner.vue'
import SessionStatus from './SessionStatus.vue'
import { closedReason, saveLabel } from './status'
import { useDocument } from './useDocument'

const props = defineProps<{ id: string }>()
const router = useRouter()
const { doc, loadError, actionError, isOwner, load, rename, download, remove } = useDocument(props.id)

// Live-session state, reported by the editor.
const connection = ref<ConnectionState>('connecting')
const save = ref<SaveState>({ kind: 'saved', revision: null })
const canEdit = ref(false)
const unsynced = ref(false)
const draft = ref<OfflineDraft | null>(null)
const peers = ref<Peer[]>([])
const notice = ref<string | null>(null)
const ended = ref<string | null>(null)
const editor = ref<InstanceType<typeof CollabEditor> | null>(null)

const me = computed(() => ({
  name: session.user?.username ?? 'me',
  color: colorFor(session.user?.userId ?? 'me'),
}))

onMounted(load)

const whenSaved = async () => (editor.value ? editor.value.whenSaved() : true)

async function onRename(title: string, done: (ok: boolean) => void) {
  done(await rename(title))
}

async function onRemove() {
  if (!doc.value || !confirm(`Delete "${doc.value.title}"? This can't be undone from the UI.`)) return
  if (await remove()) await router.push('/documents')
}

function restore(content: string, version: number) {
  editor.value?.replaceText(content)
  notice.value = `Restored v${version} into the editor for everyone.`
}
</script>

<template>
  <UiAlert v-if="loadError">{{ loadError }}</UiAlert>
  <div v-else-if="doc" class="layout">
    <DocumentHeader class="header rise" :doc="doc" :can-edit="canEdit" :is-owner="isOwner"
                    @rename="onRename" @download="download(whenSaved)" @remove="onRemove" />
    <section class="main rise" style="--i: 1">
      <UiAlert v-if="actionError" dismissible @dismiss="actionError = null">{{ actionError }}</UiAlert>
      <UiAlert v-if="notice" kind="notice" dismissible @dismiss="notice = null">{{ notice }}</UiAlert>
      <UiAlert v-if="ended">{{ ended }}</UiAlert>
      <DraftBanner v-if="draft" :draft="draft" :can-edit="canEdit"
                   @use="editor?.useDraft()" @discard="editor?.discardDraft()" />
      <div class="sheet">
        <SessionStatus :peers="peers" :connection="connection" :save-text="saveLabel(canEdit, save, { connection, unsynced })"
                       :save-failed="save.kind === 'rejected'" />
        <CollabEditor
          ref="editor"
          :document-id="doc.documentId"
          :type="doc.type"
          :user="me"
          :user-id="session.user?.userId ?? ''"
          @connection="connection = $event"
          @save="save = $event"
          @sync="unsynced = $event"
          @draft="draft = $event"
          @access="canEdit = $event"
          @peers="peers = $event"
          @notice="notice = $event"
          @closed="ended = closedReason($event)"
        />
      </div>
    </section>
    <DocumentSidebar class="sidebar rise" style="--i: 2" :document-id="doc.documentId" :can-edit="canEdit"
                     :is-owner="isOwner" :before-publish="whenSaved" @restore="restore" />
  </div>
  <p v-else class="muted">Loading…</p>
</template>

<style scoped>
.layout {
  display: grid; gap: 1.25rem 1.5rem; align-items: start;
  grid-template-columns: minmax(0, 1fr) minmax(300px, 380px);
  grid-template-areas: 'header header' 'main sidebar';
}
.header { grid-area: header; }
.main { grid-area: main; display: flex; flex-direction: column; gap: 0.75rem; min-width: 0; }
.sidebar { grid-area: sidebar; position: sticky; top: 4.5rem; }
.sheet {
  background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lift); overflow: hidden;
}
@media (max-width: 960px) {
  .layout { grid-template-columns: 1fr; grid-template-areas: 'header' 'main' 'sidebar'; }
  .sidebar { position: static; }
}
</style>
