<script setup lang="ts">
/** A labelled form control: the label wraps the slot, so no ids are needed. */
defineProps<{ label: string; hint?: string }>()
</script>

<template>
  <label class="field">
    <span class="label">{{ label }}</span>
    <slot />
    <span v-if="hint" class="hint">{{ hint }}</span>
  </label>
</template>

<style scoped>
.field { display: flex; flex-direction: column; gap: 0.35rem; }
.label { font: 500 0.7rem/1 var(--font-mono); letter-spacing: 0.09em; text-transform: uppercase; color: var(--ink-soft); }
.hint { font-size: 0.8rem; color: var(--muted); }
</style>
