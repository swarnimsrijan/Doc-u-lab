<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { basicSetup } from 'codemirror'
import { Compartment, EditorState, type Extension } from '@codemirror/state'
import { EditorView } from '@codemirror/view'
import { markdown } from '@codemirror/lang-markdown'
import { json } from '@codemirror/lang-json'
import { yaml } from '@codemirror/lang-yaml'
import { xml } from '@codemirror/lang-xml'
import { yCollab } from 'y-codemirror.next'
import type * as Y from 'yjs'
import type { Awareness } from 'y-protocols/awareness'
import { CollabClient, type ConnectionState, type SaveState } from '../collab/CollabClient'
import { peersFrom, type Peer } from '../collab/presence'
import { accessToken } from '../api/http'
import type { DocumentType } from '../api/types'

const props = defineProps<{
  documentId: string
  type: DocumentType
  user: { name: string; color: string }
}>()

const emit = defineEmits<{
  connection: [state: ConnectionState]
  save: [state: SaveState]
  access: [canEdit: boolean]
  peers: [peers: Peer[]]
  notice: [message: string]
  closed: [code: number]
}>()

const host = ref<HTMLElement | null>(null)
const view = shallowRef<EditorView | null>(null)
const editable = new Compartment()
let client: CollabClient | null = null
let lastSave: SaveState = { kind: 'saved', revision: null }
const saveWaiters: (() => void)[] = []

function language(type: DocumentType): Extension {
  switch (type) {
    case 'MARKDOWN':
    case 'MERMAID':
      return markdown()
    case 'JSON':
      return json()
    case 'YAML':
      return yaml()
    case 'XML':
      return xml()
  }
}

function mountEditor(text: Y.Text, awareness: Awareness, canEdit: boolean) {
  view.value?.destroy()
  if (!host.value) return
  view.value = new EditorView({
    parent: host.value,
    state: EditorState.create({
      doc: text.toString(),
      extensions: [
        basicSetup,
        language(props.type),
        EditorView.lineWrapping,
        editable.of([EditorState.readOnly.of(!canEdit), EditorView.editable.of(canEdit)]),
        yCollab(text, awareness),
      ],
    }),
  })
  const publishPeers = () => emit('peers', peersFrom(awareness.getStates() as Map<number, Record<string, unknown>>, awareness.clientID))
  awareness.on('change', publishPeers)
  publishPeers()
}

onMounted(() => {
  const proto = location.protocol === 'https:' ? 'wss' : 'ws'
  client = new CollabClient({
    documentId: props.documentId,
    baseUrl: `${proto}://${location.host}`,
    getToken: accessToken,
    user: props.user,
  })
  client.on('doc', (_doc, text, awareness) => mountEditor(text, awareness, client?.canEdit ?? false))
  client.on('access', (canEdit) => {
    view.value?.dispatch({
      effects: editable.reconfigure([EditorState.readOnly.of(!canEdit), EditorView.editable.of(canEdit)]),
    })
    emit('access', canEdit)
  })
  client.on('connection', (s) => emit('connection', s))
  client.on('save', (s) => {
    lastSave = s
    if (s.kind === 'saved') saveWaiters.splice(0).forEach((resolve) => resolve())
    emit('save', s)
  })
  client.on('notice', (m) => emit('notice', m))
  client.on('closed', (code) => emit('closed', code))
  client.connect()
  window.addEventListener('beforeunload', flush)
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', flush)
  view.value?.destroy()
  client?.destroy()
  client = null
})

function flush() {
  client?.flush()
}

/** Resolves once everything typed so far has been saved (or after {@code timeoutMs}). */
function whenSaved(timeoutMs = 4000): Promise<boolean> {
  client?.flush()
  if (lastSave.kind === 'saved') return Promise.resolve(true)
  return new Promise((resolve) => {
    const timer = setTimeout(() => resolve(false), timeoutMs)
    saveWaiters.push(() => {
      clearTimeout(timer)
      resolve(true)
    })
  })
}

/** Replaces the text for everyone (e.g. restoring a version). */
function replaceText(content: string) {
  client?.replaceText(content)
}

defineExpose({ whenSaved, replaceText })
</script>

<template>
  <div ref="host" class="editor" data-test="editor" />
</template>
