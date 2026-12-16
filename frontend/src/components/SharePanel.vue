<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { sharing, users } from '../api/client'
import { ApiError } from '../api/http'
import type { Collaborator, ShareRole } from '../api/types'
import { usernames } from './usernames'

const props = defineProps<{ documentId: string }>()

const list = ref<Collaborator[]>([])
const identifier = ref('')
const role = ref<ShareRole>('EDITOR')
const error = ref<string | null>(null)
const names = usernames()

async function load() {
  list.value = await sharing.list(props.documentId)
  await names.resolve(list.value.map((c) => c.userId))
}

async function share() {
  error.value = null
  try {
    const user = await users.lookup(identifier.value.trim())
    await sharing.share(props.documentId, user.userId, role.value)
    identifier.value = ''
    await load()
  } catch (e) {
    error.value = e instanceof ApiError ? (e.status === 404 ? 'No user with that email or username.' : e.message) : 'Sharing failed.'
  }
}

async function change(userId: string, next: ShareRole) {
  await sharing.share(props.documentId, userId, next)
  await load()
}

async function revoke(userId: string) {
  await sharing.revoke(props.documentId, userId)
  await load()
}

onMounted(() => load().catch(() => (error.value = 'Could not load collaborators.')))
</script>

<template>
  <section class="panel" data-test="share-panel">
    <h2>Share</h2>
    <form class="row" @submit.prevent="share">
      <input v-model="identifier" name="share-identifier" placeholder="Email or username" required />
      <select v-model="role" name="share-role" aria-label="Role">
        <option value="EDITOR">Editor</option>
        <option value="READER">Reader</option>
      </select>
      <button type="submit">Share</button>
    </form>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <ul class="plain">
      <li v-for="c in list" :key="c.userId" class="row between">
        <span>{{ names.of(c.userId) }}</span>
        <span class="row">
          <select :value="c.access" :aria-label="`Role for ${names.of(c.userId)}`"
                  @change="change(c.userId, ($event.target as HTMLSelectElement).value as ShareRole)">
            <option value="EDITOR">Editor</option>
            <option value="READER">Reader</option>
          </select>
          <button class="link danger" type="button" @click="revoke(c.userId)">Remove</button>
        </span>
      </li>
      <li v-if="list.length === 0" class="muted">Only you can see this document.</li>
    </ul>
  </section>
</template>
