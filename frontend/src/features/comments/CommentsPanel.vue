<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { comments } from '../../api/client'
import type { CommentNode, CommentType } from '../../api/types'
import { session } from '../../auth/session'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiEmpty } from '../../shared/ui'
import { usernames } from '../users/usernames'
import CommentComposer from './CommentComposer.vue'
import CommentItem from './CommentItem.vue'
import { authorIds, flatten, MAX_INDENT } from './thread'

const props = defineProps<{ documentId: string }>()

const thread = ref<CommentNode[]>([])
const replyTo = ref<string | null>(null)
const names = usernames()
const { busy, error, run } = useAction()

async function load() {
  thread.value = await comments.thread(props.documentId)
  await names.resolve(authorIds(thread.value))
}

/** Runs a change, then reloads the thread. True when it worked. */
async function change(action: () => Promise<unknown>): Promise<boolean> {
  return (await run(async () => {
    await action()
    await load()
    return true
  })) ?? false
}

const add = (text: string, type: CommentType) => change(() => comments.add(props.documentId, text, type))
const reply = (id: string, text: string) => change(() => comments.reply(props.documentId, id, text))
const remove = (id: string) => change(() => comments.remove(props.documentId, id))

onMounted(() => run(load, 'Could not load comments.'))
</script>

<template>
  <section class="panel" data-test="comments-panel">
    <h2 class="sr-only">Comments</h2>
    <CommentComposer :busy="busy" :send="add" />
    <UiAlert v-if="error">{{ error }}</UiAlert>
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
    <UiEmpty v-else>No comments yet. Questions, bugs and suggestions go here.</UiEmpty>
  </section>
</template>

<style scoped>
.panel { display: flex; flex-direction: column; gap: 1rem; }
.thread { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 0.9rem; }
.thread > li { margin-left: calc(var(--depth) * 1rem); }
.thread > li.nested { padding-left: 0.75rem; border-left: 2px solid var(--rule); }
</style>
