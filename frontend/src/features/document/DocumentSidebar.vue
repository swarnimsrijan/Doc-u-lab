<script setup lang="ts">
import { computed, ref } from 'vue'
import { UiTabs } from '../../shared/ui'
import CommentsPanel from '../comments/CommentsPanel.vue'
import SharePanel from '../sharing/SharePanel.vue'
import VersionsPanel from '../versions/VersionsPanel.vue'

type Tab = 'comments' | 'versions' | 'share'

const props = defineProps<{
  documentId: string
  canEdit: boolean
  isOwner: boolean
  beforePublish: () => Promise<boolean>
}>()
defineEmits<{ restore: [content: string, version: number] }>()

const tab = ref<Tab>('comments')
const tabs = computed(() => [
  { id: 'comments' as const, label: 'Comments' },
  { id: 'versions' as const, label: 'Versions' },
  ...(props.isOwner ? [{ id: 'share' as const, label: 'Share' }] : []),
])
</script>

<template>
  <aside class="side">
    <UiTabs v-model="tab" :tabs="tabs" label="Document panels" />
    <div class="body" role="tabpanel">
      <CommentsPanel v-if="tab === 'comments'" :document-id="documentId" />
      <VersionsPanel v-else-if="tab === 'versions'" :document-id="documentId" :can-edit="canEdit"
                     :before-publish="beforePublish" @restore="(c, v) => $emit('restore', c, v)" />
      <SharePanel v-else-if="tab === 'share' && isOwner" :document-id="documentId" />
    </div>
  </aside>
</template>

<style scoped>
.side {
  background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sheet); overflow: hidden;
}
.side :deep([role='tablist']) { padding: 0.2rem 0.6rem 0; background: var(--paper); }
.body { padding: 1rem; max-height: calc(100vh - 12rem); overflow: auto; }
</style>
