<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { sharing, users } from '../../api/client'
import type { Collaborator, ShareRole } from '../../api/types'
import { colorFor } from '../../collab/presence'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiAvatar, UiButton, UiEmpty } from '../../shared/ui'
import { usernames } from '../users/usernames'
import RoleSelect from './RoleSelect.vue'

const props = defineProps<{ documentId: string }>()

const list = ref<Collaborator[]>([])
const identifier = ref('')
const role = ref<ShareRole>('EDITOR')
const names = usernames()
const { busy, error, run } = useAction()

async function load() {
  list.value = await sharing.list(props.documentId)
  await names.resolve(list.value.map((c) => c.userId))
}

async function share() {
  await run(async () => {
    const user = await users.lookup(identifier.value.trim())
    await sharing.share(props.documentId, user.userId, role.value)
    identifier.value = ''
    await load()
  }, 'Sharing failed.', { status: { 404: 'No user with that email or username.' } })
}

const change = (userId: string, next: ShareRole) =>
  run(async () => {
    await sharing.share(props.documentId, userId, next)
    await load()
  }, 'Could not change the role.')

const revoke = (userId: string) =>
  run(async () => {
    await sharing.revoke(props.documentId, userId)
    await load()
  }, 'Could not remove access.')

onMounted(() => run(load, 'Could not load collaborators.'))
</script>

<template>
  <section class="panel" data-test="share-panel">
    <h2 class="sr-only">Share</h2>
    <form class="invite" data-test="share-form" @submit.prevent="share">
      <label class="sr-only" for="share-identifier">Email or username</label>
      <input id="share-identifier" v-model="identifier" name="share-identifier" placeholder="Email or username" required />
      <RoleSelect v-model="role" name="share-role" label="Role" />
      <UiButton type="submit" variant="primary" size="sm" :busy="busy">Share</UiButton>
    </form>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <ul v-if="list.length" class="people">
      <li v-for="c in list" :key="c.userId">
        <UiAvatar :name="names.of(c.userId)" :color="colorFor(c.userId)" size="sm" />
        <span class="name">{{ names.of(c.userId) }}</span>
        <RoleSelect :model-value="c.access === 'READER' ? 'READER' : 'EDITOR'" :label="`Role for ${names.of(c.userId)}`"
                    @update:model-value="change(c.userId, $event)" />
        <UiButton variant="danger" size="sm" :aria-label="`Remove ${names.of(c.userId)}`" @click="revoke(c.userId)">Remove</UiButton>
      </li>
    </ul>
    <UiEmpty v-else>Only you can see this document.</UiEmpty>
  </section>
</template>

<style scoped>
.panel { display: flex; flex-direction: column; gap: 1rem; }
.invite { display: flex; gap: 0.4rem; flex-wrap: wrap; }
.invite input { flex: 1 1 10rem; }
.people { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; }
.people li { display: flex; align-items: center; gap: 0.55rem; padding: 0.55rem 0; border-bottom: 1px dashed var(--rule); }
.people li:last-child { border-bottom: none; }
.name { flex: 1; font-weight: 550; overflow-wrap: anywhere; }
.people select { font-size: 0.85rem; padding: 0.25rem 0.45rem; }
</style>
