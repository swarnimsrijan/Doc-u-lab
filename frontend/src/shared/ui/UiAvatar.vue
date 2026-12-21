<script setup lang="ts">
import { initials } from '../format'

/** A round initials badge in the person's presence colour. */
withDefaults(defineProps<{ name: string; color: string; size?: 'sm' | 'md' }>(), { size: 'md' })
</script>

<template>
  <span :class="['avatar', size]" :style="{ '--who': color }" :title="name" :aria-label="name" role="img">
    {{ initials(name) }}
  </span>
</template>

<style scoped>
.avatar {
  display: inline-grid; place-items: center; border-radius: 50%;
  background: var(--who); color: #fff; font: 600 0.68rem/1 var(--font-mono); letter-spacing: 0.02em;
  box-shadow: 0 0 0 2px var(--sheet);
  text-shadow: 0 1px 0 rgb(0 0 0 / 0.25);
}
.md { width: 1.9rem; height: 1.9rem; }
.sm { width: 1.5rem; height: 1.5rem; font-size: 0.6rem; }
</style>
