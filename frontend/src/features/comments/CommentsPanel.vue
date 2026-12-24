<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { comments } from '../../api/client'
import type { CommentNode, CommentType } from '../../api/types'
import { session } from '../../auth/session'
import { errorMessage } from '../../shared/errors'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiEmpty } from '../../shared/ui'
import { usernames } from '../users/usernames'
import CommentComposer from './CommentComposer.vue'
import CommentItem from './CommentItem.vue'
import { commentOutbox, type QueuedComment } from './commentOutbox'
import { authorIds, commentType, flatten, MAX_INDENT } from './thread'

const props = defineProps<{ documentId: string }>()

const thread = ref<CommentNode[]>([])
const replyTo = ref<string | null>(null)
const names = usernames()
const { busy, error, run } = useAction()
const userId = computed(() => session.user?.userId ?? '')
/** Comments written here that haven't reached comment-service yet. */
const waiting = computed(() => commentOutbox.pending(userId.value, props.documentId))

async function load() {
  thread.value = await comments.thread(props.documentId)
  await names.resolve(authorIds(thread.value))
}

/** Queues and posts; offline it stays queued and is posted later. True unless it was refused. */
async function submit(parentId: string | null, text: string, type: CommentType | null): Promise<boolean> {
  error.value = null
  busy.value = true
  try {
    const result = await commentOutbox.submit({ userId: userId.value, documentId: props.documentId, parentId, text, type })
    if (result.status === 'refused') {
      error.value = errorMessage(result.error, 'The comment was not added.')
      return false
    }
    if (result.status === 'sent') await load().catch(() => {})
    return true
  } finally {
    busy.value = false
  }
}

const add = (text: string, type: CommentType) => submit(null, text, type)
const reply = (id: string, text: string) => submit(id, text, null)
const remove = (id: string) => run(async () => {
  await comments.remove(props.documentId, id)
  await load()
})

async function retry() {
  if (await commentOutbox.flush(userId.value)) await load().catch(() => {})
}

function discard(item: QueuedComment) {
  if (confirm('Discard this unsent comment?')) commentOutbox.discard(item.key)
}

// Queued comments posted in the background (back online) belong in the thread now.
watch(() => waiting.value.filter((i) => !i.error).length, (now, before) => {
  if (now < before) void load().catch(() => {})
})

onMounted(async () => {
  await run(load, 'Could not load comments.')
  if (waiting.value.length) await retry()
})
</script>

<template>
  <section class="panel" data-test="comments-panel">
    <h2 class="sr-only">Comments</h2>
    <CommentComposer :busy="busy" :send="add" />
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <ol v-if="waiting.length" class="waiting" data-test="comments-waiting" aria-label="Comments waiting to be sent">
      <li v-for="item in waiting" :key="item.key" :class="{ refused: item.error }">
        <p class="text">{{ item.text }}</p>
        <p class="state">
          <template v-if="item.error">Not sent: {{ item.error }}</template>
          <template v-else>{{ item.parentId ? 'Reply' : commentType(item.type ?? 'SUGGESTION').label }} · waiting for the network</template>
        </p>
        <div class="actions">
          <UiButton v-if="!item.error" variant="ghost" size="sm" @click="retry">Try now</UiButton>
          <UiButton variant="ghost" size="sm" @click="discard(item)">Discard</UiButton>
        </div>
      </li>
    </ol>
    <ol v-if="thread.length" class="thread">
      <li v-for="{ node, depth } in flatten(thread)" :key="node.commentId" :class="{ nested: depth > 0 }"
          :style="{ '--depth': Math.min(depth, MAX_INDENT) }">
        <CommentItem
          :node="node"
          :author="names.of(node.commenterId)"
          :mine="node.commenterId === session.user?.userId"
          :reply-open="replyTo === node.commentId"
          :reply="reply"
          @toggle-reply="replyTo = replyTo === node.commentId ? null : node.commentId"
          @remove="remove(node.commentId)"
        />
      </li>
    </ol>
    <UiEmpty v-else-if="!waiting.length">No comments yet. Questions, bugs and suggestions go here.</UiEmpty>
  </section>
</template>

<style scoped>
.panel { display: flex; flex-direction: column; gap: 1rem; }
.thread { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.9rem; }
.thread > li { margin-left: calc(var(--depth) * 1rem); }
.thread > li.nested { padding-left: 0.75rem; border-left: 2px solid var(--rule); }
.waiting { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.5rem; }
.waiting > li {
  padding: 0.5rem 0.65rem; border: 1px dashed var(--rule); border-radius: var(--radius);
  background: var(--warn-wash);
}
.waiting > li.refused { background: var(--danger-wash); }
.waiting .text { white-space: pre-wrap; overflow-wrap: anywhere; font-size: 0.93rem; margin: 0; }
.waiting .state { margin: 0.2rem 0 0; color: var(--muted); font: 0.72rem/1.3 var(--font-mono); }
.waiting .actions { display: flex; gap: 0.1rem; }
</style>
