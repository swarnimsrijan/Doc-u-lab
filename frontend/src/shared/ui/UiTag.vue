<script setup lang="ts">
/** A small monospace label, like the ones on specimen jars. `color` tints the border and dot. */
defineProps<{ color?: string }>()
</script>

<template>
  <span class="tag" :style="color ? { '--tag': color } : undefined"><span v-if="color" class="dot" aria-hidden="true" /><slot /></span>
</template>

<style scoped>
.tag {
  --tag: var(--rule-strong);
  display: inline-flex; align-items: center; gap: 0.35rem;
  font: 500 0.68rem/1 var(--font-mono); letter-spacing: 0.08em; text-transform: uppercase;
  color: var(--ink-soft); padding: 0.28rem 0.45rem; border: 1px solid var(--tag); border-radius: var(--radius-sm);
  background: var(--sheet); white-space: nowrap;
}
.dot { width: 0.42rem; height: 0.42rem; border-radius: 1px; background: var(--tag); }
</style>
