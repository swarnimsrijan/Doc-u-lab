<script setup lang="ts" generic="T extends string">
/** Tab buttons (ARIA tablist with arrow-key navigation). The panel content is the caller's. */
const props = defineProps<{ tabs: { id: T; label: string }[]; label: string }>()
const model = defineModel<T>({ required: true })

function move(step: number, event: KeyboardEvent) {
  const i = props.tabs.findIndex((t) => t.id === model.value)
  const next = props.tabs[(i + step + props.tabs.length) % props.tabs.length]
  if (!next) return
  model.value = next.id
  const list = (event.currentTarget as HTMLElement).parentElement
  list?.querySelector<HTMLButtonElement>(`[data-tab="${next.id}"]`)?.focus()
}
</script>

<template>
  <div class="tabs" role="tablist" :aria-label="label">
    <button
      v-for="t in tabs"
      :key="t.id"
      role="tab"
      type="button"
      :data-tab="t.id"
      :data-test="`tab-${t.id}`"
      :aria-selected="model === t.id"
      :tabindex="model === t.id ? 0 : -1"
      :class="{ active: model === t.id }"
      @click="model = t.id"
      @keydown.right.prevent="move(1, $event)"
      @keydown.left.prevent="move(-1, $event)"
    >
      {{ t.label }}
    </button>
  </div>
</template>

<style scoped>
.tabs { display: flex; gap: 0.15rem; border-bottom: 1px solid var(--rule); }
button {
  position: relative; border: none; background: none; cursor: pointer;
  padding: 0.55rem 0.75rem 0.6rem; color: var(--muted);
  font: 500 0.72rem/1 var(--font-mono); letter-spacing: 0.09em; text-transform: uppercase;
}
button:hover { color: var(--ink); }
button.active { color: var(--ink); }
button::after {
  content: ''; position: absolute; left: 0.6rem; right: 0.6rem; bottom: -1px; height: 2px;
  background: var(--accent); transform: scaleX(0); transition: transform 180ms var(--ease);
}
button.active::after { transform: scaleX(1); }
</style>
