<script setup lang="ts">
/** The one button. `primary` for the main action of a form, `ghost` for inline actions. */
withDefaults(
  defineProps<{
    variant?: 'primary' | 'secondary' | 'ghost' | 'danger'
    size?: 'sm' | 'md'
    type?: 'button' | 'submit'
    busy?: boolean
  }>(),
  { variant: 'secondary', size: 'md', type: 'button', busy: false },
)
</script>

<template>
  <button :type="type" :class="['btn', variant, size]" :disabled="busy || undefined" :aria-busy="busy || undefined">
    <slot />
  </button>
</template>

<style scoped>
.btn {
  display: inline-flex; align-items: center; justify-content: center; gap: 0.4rem;
  border: 1px solid transparent; border-radius: var(--radius); cursor: pointer;
  font-weight: 520; line-height: 1.2; white-space: nowrap;
  transition: background-color 120ms var(--ease), border-color 120ms var(--ease), transform 80ms var(--ease);
}
.btn:active:not(:disabled) { transform: translateY(1px); }
.btn:disabled { opacity: 0.55; cursor: default; }
.md { padding: 0.5rem 0.95rem; font-size: 0.95rem; }
.sm { padding: 0.25rem 0.55rem; font-size: 0.85rem; }

.primary { background: var(--accent); color: var(--on-accent); box-shadow: inset 0 -2px 0 rgb(0 0 0 / 0.15); }
.primary:hover:not(:disabled) { background: var(--accent-ink); }
.secondary { background: var(--sheet); color: var(--ink); border-color: var(--rule-strong); }
.secondary:hover:not(:disabled) { border-color: var(--ink-soft); }
.ghost { background: none; color: var(--accent-ink); }
.ghost:hover:not(:disabled) { background: var(--accent-wash); }
.danger { background: none; color: var(--danger); }
.danger:hover:not(:disabled) { background: var(--danger-wash); }
</style>
