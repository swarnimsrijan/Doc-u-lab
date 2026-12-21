<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { versions } from '../../api/client'
import type { Version, VersionSummary } from '../../api/types'
import { formatDateTime, formatRelative } from '../../shared/format'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiEmpty } from '../../shared/ui'
import { usernames } from '../users/usernames'
import VersionViewer from './VersionViewer.vue'

const props = defineProps<{
  documentId: string
  canEdit: boolean
  /** Makes sure the latest typing is saved before publishing. */
  beforePublish: () => Promise<boolean>
}>()
const emit = defineEmits<{ restore: [content: string, version: number] }>()

const list = ref<VersionSummary[]>([])
const summary = ref('')
const viewing = ref<Version | null>(null)
const names = usernames()
const { busy, error, run } = useAction()

async function load() {
  list.value = await versions.list(props.documentId)
  await names.resolve(list.value.map((v) => v.publishedBy))
}

async function publish() {
  if (!(await props.beforePublish())) {
    error.value = 'Your latest changes are not saved yet; try again in a moment.'
    return
  }
  await run(async () => {
    await versions.publish(props.documentId, summary.value.trim() || undefined)
    summary.value = ''
    await load()
  }, 'Publishing failed.', { code: { NOTHING_TO_PUBLISH: 'Nothing changed since the last version.' } })
}

const view = (n: number) => run(async () => (viewing.value = await versions.get(props.documentId, n)), 'Could not open that version.')

function restore() {
  if (!viewing.value) return
  emit('restore', viewing.value.content, viewing.value.versionNumber)
  viewing.value = null
}

onMounted(() => run(load, 'Could not load versions.'))
</script>

<template>
  <section class="panel" data-test="versions-panel">
    <h2 class="sr-only">Versions</h2>
    <form v-if="canEdit" class="publish" data-test="publish-form" @submit.prevent="publish">
      <label class="sr-only" for="change-summary">What changed?</label>
      <input id="change-summary" v-model="summary" name="change-summary" placeholder="What changed? (optional)" maxlength="500" />
      <UiButton type="submit" variant="primary" size="sm" :busy="busy">Publish</UiButton>
    </form>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <VersionViewer v-if="viewing" :version="viewing" :can-restore="canEdit" @restore="restore" @close="viewing = null" />
    <ol v-if="list.length" class="timeline">
      <li v-for="v in list" :key="v.versionNumber">
        <span class="num mono">v{{ v.versionNumber }}</span>
        <span class="what">
          <span class="summary">{{ v.changeSummary || 'No summary' }}</span>
          <span class="meta">{{ names.of(v.publishedBy) }} ·
            <time :datetime="v.publishedAt" :title="formatDateTime(v.publishedAt)">{{ formatRelative(v.publishedAt) }}</time></span>
        </span>
        <UiButton variant="ghost" size="sm" :aria-label="`View v${v.versionNumber}`" @click="view(v.versionNumber)">View</UiButton>
      </li>
    </ol>
    <UiEmpty v-else>No versions yet. Publish one to keep a snapshot you can restore.</UiEmpty>
  </section>
</template>

<style scoped>
.panel { display: flex; flex-direction: column; gap: 1rem; }
.publish { display: flex; gap: 0.4rem; }
.publish input { flex: 1; }
.timeline { list-style: none; margin: 0; padding: 0; position: relative; }
/* A vertical rule joining the version numbers, like a lab log. */
.timeline:has(li + li)::before { content: ''; position: absolute; left: 1.05rem; top: 0.6rem; bottom: 0.6rem; width: 1px; background: var(--rule-strong); }
.timeline li { position: relative; display: flex; align-items: center; gap: 0.7rem; padding: 0.45rem 0; }
.num {
  position: relative; flex: none; width: 2.1rem; text-align: center; padding: 0.2rem 0;
  font-size: 0.72rem; font-weight: 500; background: var(--sheet); border: 1px solid var(--rule-strong); border-radius: var(--radius-sm);
}
.timeline li:first-child .num { border-color: var(--accent); color: var(--accent-ink); }
.what { flex: 1; display: flex; flex-direction: column; gap: 0.15rem; min-width: 0; }
.summary { font-size: 0.92rem; overflow-wrap: anywhere; }
.meta { font: 0.72rem/1.3 var(--font-mono); color: var(--muted); }
</style>
