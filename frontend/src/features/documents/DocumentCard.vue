<script setup lang="ts">
import type { DocumentSummary } from '../../api/types'
import { formatDateTime, formatRelative } from '../../shared/format'
import { UiTag } from '../../shared/ui'
import { accessLabel, typeColor, typeLabel } from './documentTypes'

defineProps<{ doc: DocumentSummary }>()
</script>

<template>
  <RouterLink :to="`/documents/${doc.documentId}`" class="card" :style="{ '--spine': typeColor(doc.type) }">
    <span class="title">{{ doc.title }}</span>
    <span class="tags">
      <UiTag :color="typeColor(doc.type)">{{ typeLabel(doc.type) }}</UiTag>
      <UiTag>{{ accessLabel(doc.myAccess) }}</UiTag>
      <UiTag>{{ doc.currentVersion ? `v${doc.currentVersion}` : 'draft' }}</UiTag>
    </span>
    <time class="when" :datetime="doc.updatedAt" :title="formatDateTime(doc.updatedAt)">
      Edited {{ formatRelative(doc.updatedAt) }}
    </time>
  </RouterLink>
</template>

<style scoped>
.card {
  position: relative; display: flex; flex-direction: column; gap: 0.85rem; min-height: 9.5rem;
  padding: 1.1rem 1.1rem 0.9rem 1.4rem; color: var(--ink); text-decoration: none;
  background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius);
  box-shadow: var(--shadow-sheet); overflow: hidden;
  transition: transform 160ms var(--ease), box-shadow 160ms var(--ease), border-color 160ms var(--ease);
}
/* The coloured spine, like an index card's tab. */
.card::before { content: ''; position: absolute; inset: 0 auto 0 0; width: 5px; background: var(--spine); }
/* Ruled lines on the card face. */
.card::after {
  content: ''; position: absolute; inset: auto 0 0 0; height: 2.6rem; pointer-events: none;
  background: repeating-linear-gradient(transparent 0 12px, var(--rule) 12px 13px); opacity: 0.55;
}
.card:hover { transform: translateY(-2px) rotate(-0.25deg); box-shadow: var(--shadow-lift); border-color: var(--rule-strong); }
.title { font: 540 1.2rem/1.2 var(--font-display); letter-spacing: -0.01em; overflow-wrap: anywhere; }
.tags { display: flex; flex-wrap: wrap; gap: 0.35rem; }
.when { margin-top: auto; position: relative; z-index: 1; font: 0.75rem/1 var(--font-mono); color: var(--muted); }
</style>
