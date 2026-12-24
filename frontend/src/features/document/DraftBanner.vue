<script setup lang="ts">
import { ref } from 'vue'
import type { OfflineDraft } from '../../collab/offlineStore'
import { UiButton } from '../../shared/ui'
import { draftMessage } from './status'

/** Offline edits that couldn't be merged: put them back, copy them, or let them go. */
const props = defineProps<{ draft: OfflineDraft; canEdit: boolean }>()
const emit = defineEmits<{ use: []; discard: [] }>()
const copied = ref(false)

async function copy() {
  await navigator.clipboard.writeText(props.draft.text)
  copied.value = true
}

function discard() {
  if (confirm('Discard your unsynced version? It is only kept on this device.')) emit('discard')
}
</script>

<template>
  <div class="draft" role="status" data-test="draft-banner">
    <p>{{ draftMessage(draft.reason) }}</p>
    <div class="actions">
      <UiButton v-if="canEdit && draft.reason === 'replaced'" variant="primary" size="sm" data-test="draft-use"
                @click="emit('use')">Use my version</UiButton>
      <UiButton size="sm" data-test="draft-copy" @click="copy">{{ copied ? 'Copied' : 'Copy my version' }}</UiButton>
      <UiButton variant="ghost" size="sm" data-test="draft-discard" @click="discard">Discard</UiButton>
    </div>
  </div>
</template>

<style scoped>
.draft {
  display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 0.6rem;
  padding: 0.6rem 0.8rem; border-radius: var(--radius); font-size: 0.92rem;
  background: var(--warn-wash); border: 1px solid color-mix(in srgb, var(--warn) 35%, transparent);
}
.draft p { margin: 0; flex: 1 1 20rem; }
.actions { display: flex; gap: 0.4rem; }
</style>
