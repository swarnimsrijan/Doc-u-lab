<script setup lang="ts">
/** An error (announced right away) or a notice (announced politely), optionally dismissible. */
withDefaults(defineProps<{ kind?: 'error' | 'notice'; dismissible?: boolean }>(), {
  kind: 'error',
  dismissible: false,
})
defineEmits<{ dismiss: [] }>()
</script>

<template>
  <div :class="['alert', kind]" :role="kind === 'error' ? 'alert' : 'status'">
    <span class="mark" aria-hidden="true">{{ kind === 'error' ? '!' : 'i' }}</span>
    <p class="text"><slot /></p>
    <button v-if="dismissible" class="close" type="button" aria-label="Dismiss" @click="$emit('dismiss')">×</button>
  </div>
</template>

<style scoped>
.alert {
  display: flex; align-items: flex-start; gap: 0.6rem;
  padding: 0.55rem 0.75rem; border-radius: var(--radius); border: 1px solid; font-size: 0.92rem;
}
.error { background: var(--danger-wash); border-color: color-mix(in srgb, var(--danger) 35%, transparent); color: var(--danger); }
.notice { background: var(--live-wash); border-color: color-mix(in srgb, var(--live) 35%, transparent); color: var(--ink); }
.mark {
  flex: none; width: 1.25rem; height: 1.25rem; border-radius: 50%; display: grid; place-items: center;
  font: 600 0.75rem/1 var(--font-mono); color: var(--sheet);
}
.error .mark { background: var(--danger); }
.notice .mark { background: var(--live); }
.text { flex: 1; }
.close {
  border: none; background: none; cursor: pointer; font-size: 1.15rem; line-height: 1;
  color: var(--muted); padding: 0 0.2rem;
}
.close:hover { color: var(--ink); }
</style>
