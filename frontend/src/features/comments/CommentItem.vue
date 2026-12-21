<script setup lang="ts">
import { ref } from 'vue'
import type { CommentNode } from '../../api/types'
import { colorFor } from '../../collab/presence'
import { formatDateTime, formatRelative } from '../../shared/format'
import { UiAvatar, UiButton, UiTag } from '../../shared/ui'
import { commentType } from './thread'

const props = defineProps<{
  node: CommentNode
  author: string
  mine: boolean
  replyOpen: boolean
  reply: (commentId: string, text: string) => Promise<boolean>
}>()
const emit = defineEmits<{ toggleReply: []; remove: [] }>()

const text = ref('')

async function send() {
  if (await props.reply(props.node.commentId, text.value.trim())) {
    text.value = ''
    emit('toggleReply')
  }
}
</script>

<template>
  <article :class="['comment', { deleted: node.deleted }]">
    <header class="by">
      <UiAvatar :name="author" :color="colorFor(node.commenterId)" size="sm" />
      <span class="who">{{ author }}</span>
      <time :datetime="node.createdAt" :title="formatDateTime(node.createdAt)">{{ formatRelative(node.createdAt) }}</time>
      <UiTag v-if="!node.deleted" class="type" :color="commentType(node.type).color">{{ commentType(node.type).label }}</UiTag>
    </header>
    <p class="text">{{ node.deleted ? 'This comment was deleted.' : node.text }}</p>
    <div v-if="!node.deleted" class="actions">
      <UiButton variant="ghost" size="sm" :aria-expanded="replyOpen" @click="$emit('toggleReply')">Reply</UiButton>
      <UiButton v-if="mine" variant="danger" size="sm" @click="$emit('remove')">Delete</UiButton>
    </div>
    <form v-if="replyOpen" class="reply" @submit.prevent="send">
      <label class="sr-only" :for="`reply-${node.commentId}`">Reply to {{ author }}</label>
      <input :id="`reply-${node.commentId}`" v-model="text" name="reply" placeholder="Reply" maxlength="5000" required />
      <UiButton type="submit" variant="primary" size="sm">Send</UiButton>
    </form>
  </article>
</template>

<style scoped>
.comment { display: flex; flex-direction: column; gap: 0.35rem; }
.by { display: flex; align-items: center; gap: 0.45rem; flex-wrap: wrap; font-size: 0.82rem; }
.who { font-weight: 600; }
time { color: var(--muted); font: 0.72rem/1 var(--font-mono); }
.type { margin-left: auto; }
.text { white-space: pre-wrap; overflow-wrap: anywhere; font-size: 0.93rem; padding-left: 1.95rem; }
.deleted .text { color: var(--muted); font-style: italic; }
.actions { display: flex; gap: 0.1rem; padding-left: 1.5rem; }
.reply { display: flex; gap: 0.4rem; padding-left: 1.95rem; }
.reply input { flex: 1; font-size: 0.9rem; padding: 0.35rem 0.55rem; }
</style>
