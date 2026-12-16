<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { versions } from '../api/client'
import { ApiError } from '../api/http'
import type { Version, VersionSummary } from '../api/types'
import { usernames } from './usernames'

const props = defineProps<{
  documentId: string
  canEdit: boolean
  /** Makes sure the latest typing is saved before publishing. */
  beforePublish: () => Promise<boolean>
}>()
const emit = defineEmits<{ restore: [content: string, version: number] }>()

const list = ref<VersionSummary[]>([])
const summary = ref('')
const error = ref<string | null>(null)
const viewing = ref<Version | null>(null)
const names = usernames()

async function load() {
  list.value = await versions.list(props.documentId)
  await names.resolve(list.value.map((v) => v.publishedBy))
}

async function publish() {
  error.value = null
  if (!(await props.beforePublish())) {
    error.value = 'Your latest changes are not saved yet; try again in a moment.'
    return
  }
  try {
    await versions.publish(props.documentId, summary.value.trim() || undefined)
    summary.value = ''
    await load()
  } catch (e) {
    error.value = e instanceof ApiError
      ? (e.code === 'NOTHING_TO_PUBLISH' ? 'Nothing changed since the last version.' : e.message)
      : 'Publishing failed.'
  }
}

async function view(n: number) {
  viewing.value = await versions.get(props.documentId, n)
}

function restore() {
  if (viewing.value) {
    emit('restore', viewing.value.content, viewing.value.versionNumber)
    viewing.value = null
  }
}

onMounted(() => load().catch(() => (error.value = 'Could not load versions.')))
</script>

<template>
  <section class="panel" data-test="versions-panel">
    <h2>Versions</h2>
    <form v-if="canEdit" class="row" @submit.prevent="publish">
      <input v-model="summary" name="change-summary" placeholder="What changed? (optional)" maxlength="500" />
      <button type="submit">Publish</button>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <ul class="plain">
      <li v-for="v in list" :key="v.versionNumber" class="row between">
        <span><strong>v{{ v.versionNumber }}</strong> {{ v.changeSummary ?? '' }}
          <span class="muted">· {{ names.of(v.publishedBy) }} · {{ new Date(v.publishedAt).toLocaleString() }}</span></span>
        <button class="link" type="button" @click="view(v.versionNumber)">View</button>
      </li>
      <li v-if="list.length === 0" class="muted">No versions published yet.</li>
    </ul>
    <div v-if="viewing" class="viewer">
      <div class="row between">
        <strong>v{{ viewing.versionNumber }}</strong>
        <span class="row">
          <button v-if="canEdit" type="button" @click="restore">Restore into the editor</button>
          <button class="link" type="button" @click="viewing = null">Close</button>
        </span>
      </div>
      <pre>{{ viewing.content }}</pre>
    </div>
  </section>
</template>
