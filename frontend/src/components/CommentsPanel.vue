<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { comments } from '../api/client'
import { ApiError } from '../api/http'
import type { CommentNode, CommentType } from '../api/types'
import { session } from '../auth/session'
import { usernames } from './usernames'

const props = defineProps<{ documentId: string }>()

const thread = ref<CommentNode[]>([])
const text = ref('')
const type = ref<CommentType>('SUGGESTION')
const replyTo = ref<string | null>(null)
const replyText = ref('')
const error = ref<string | null>(null)
const names = usernames()
const types: CommentType[] = ['SUGGESTION', 'DOUBT', 'BUG', 'CONFLICT']

function ids(nodes: CommentNode[]): string[] {
  return nodes.flatMap((n) => [n.commenterId, ...ids(n.replies)])
}

/** Depth-first, with indentation level, so the template stays flat. */
function flatten(nodes: CommentNode[], depth = 0): { node: CommentNode; depth: number }[] {
  return nodes.flatMap((node) => [{ node, depth }, ...flatten(node.replies, depth + 1)])
}

async function load() {
  thread.value = await comments.thread(props.documentId)
  await names.resolve(ids(thread.value))
}

async function run(action: () => Promise<unknown>) {
  error.value = null
  try {
    await action()
    await load()
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : 'Something went wrong.'
  }
}

const add = () => run(async () => {
  await comments.add(props.documentId, text.value.trim(), type.value)
  text.value = ''
})
const reply = (id: string) => run(async () => {
  await comments.reply(props.documentId, id, replyText.value.trim())
  replyText.value = ''
  replyTo.value = null
})
const remove = (id: string) => run(() => comments.remove(props.documentId, id))

onMounted(() => load().catch(() => (error.value = 'Could not load comments.')))
</script>

<template>
  <section class="panel" data-test="comments-panel">
    <h2>Comments</h2>
    <form class="stack" @submit.prevent="add">
      <textarea v-model="text" name="comment" rows="2" placeholder="Add a comment" maxlength="5000" required />
      <div class="row">
        <select v-model="type" name="comment-type" aria-label="Comment type">
          <option v-for="t in types" :key="t" :value="t">{{ t }}</option>
        </select>
        <button type="submit">Comment</button>
      </div>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <ul class="plain comments">
      <li v-for="{ node, depth } in flatten(thread)" :key="node.commentId" :style="{ marginLeft: `${Math.min(depth, 6) * 1.25}rem` }">
        <div class="muted small">
          <span class="badge">{{ node.type }}</span> {{ names.of(node.commenterId) }} · {{ new Date(node.createdAt).toLocaleString() }}
        </div>
        <p :class="{ muted: node.deleted }">{{ node.deleted ? '(deleted)' : node.text }}</p>
        <div v-if="!node.deleted" class="row small">
          <button class="link" type="button" @click="replyTo = replyTo === node.commentId ? null : node.commentId">Reply</button>
          <button v-if="node.commenterId === session.user?.userId" class="link danger" type="button" @click="remove(node.commentId)">Delete</button>
        </div>
        <form v-if="replyTo === node.commentId" class="row" @submit.prevent="reply(node.commentId)">
          <input v-model="replyText" name="reply" placeholder="Reply" maxlength="5000" required />
          <button type="submit">Send</button>
        </form>
      </li>
      <li v-if="thread.length === 0" class="muted">No comments yet.</li>
    </ul>
  </section>
</template>
