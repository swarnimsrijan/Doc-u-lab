<script setup lang="ts">
import type { Version } from '../../api/types'
import { UiButton } from '../../shared/ui'

defineProps<{ version: Version; canRestore: boolean }>()
defineEmits<{ restore: []; close: [] }>()
</script>

<template>
  <div class="viewer" role="region" :aria-label="`Version ${version.versionNumber}`">
    <div class="bar">
      <strong class="mono">v{{ version.versionNumber }}</strong>
      <span class="actions">
        <UiButton v-if="canRestore" variant="primary" size="sm" @click="$emit('restore')">Restore into the editor</UiButton>
        <UiButton variant="ghost" size="sm" @click="$emit('close')">Close</UiButton>
      </span>
    </div>
    <pre>{{ version.content }}</pre>
  </div>
</template>

<style scoped>
.viewer { border: 1px solid var(--rule-strong); border-radius: var(--radius); overflow: hidden; }
.bar { display: flex; justify-content: space-between; align-items: center; gap: 0.5rem; padding: 0.45rem 0.6rem; background: var(--paper); border-bottom: 1px solid var(--rule); }
.actions { display: flex; gap: 0.25rem; }
pre {
  margin: 0; max-height: 320px; overflow: auto; padding: 0.8rem 0.9rem; white-space: pre-wrap;
  font: 0.82rem/1.6 var(--font-mono); background: var(--sheet);
}
</style>
