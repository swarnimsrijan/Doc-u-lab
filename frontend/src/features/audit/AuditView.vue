<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { audit, users } from '../../api/client'
import type { AuditEvent, Page } from '../../api/types'
import { formatDateTime } from '../../shared/format'
import { useAction } from '../../shared/useAction'
import { UiAlert, UiButton, UiEmpty, UiField, UiTag } from '../../shared/ui'
import { usernames } from '../users/usernames'
import { AUDIT_TYPES, describeAudit, localToIso, userIdsOf } from './describe'

const PAGE_SIZE = 50

const route = useRoute()
const router = useRouter()
const names = usernames()
const { error, busy, run } = useAction()
const page = ref<Page<AuditEvent> | null>(null)

/** What's typed in the form. Usernames are resolved to ids when the form is applied. */
const form = reactive({ type: '', actor: '', subject: '', from: '', to: '' })

const q = (key: string): string | undefined => {
  const v = route.query[key]
  return typeof v === 'string' && v ? v : undefined
}

let latest = 0

/**
 * Filters live in the URL, so a filtered view can be reloaded or linked to. Only the newest
 * request's answer is shown: an earlier, slower one must not overwrite it.
 */
async function load() {
  const request = ++latest
  page.value = null // show "Loading…" rather than the previous filter's results
  const ids = [q('actorId'), q('userId')].filter((id): id is string => !!id)
  const result = await run(async () => {
    const found = await audit.search({
      type: q('type'), actorId: q('actorId'), userId: q('userId'), documentId: q('documentId'),
      from: q('from'), to: q('to'), page: Number(q('page') ?? 0), size: PAGE_SIZE,
    })
    await names.resolve([...userIdsOf(found.content), ...ids])
    return found
  }, 'Could not load the audit trail.', { status: { 403: 'Only admins can see the audit trail.' } })
  if (request === latest) page.value = result ?? null
}

watch(() => route.query, load, { immediate: true })

async function idOf(username: string): Promise<string | undefined> {
  const trimmed = username.trim()
  return trimmed ? (await users.lookup(trimmed)).userId : undefined
}

async function apply() {
  await run(async () => {
    const [actorId, userId] = await Promise.all([idOf(form.actor), idOf(form.subject)])
    const query: Record<string, string> = {}
    const set = (key: string, value: string | undefined) => { if (value) query[key] = value }
    set('type', form.type)
    set('actorId', actorId)
    set('userId', userId)
    set('documentId', q('documentId'))
    set('from', localToIso(form.from))
    set('to', localToIso(form.to))
    await router.push({ query })
  }, 'Could not apply the filters.', { status: { 404: 'No user with that email or username.' } })
}

function clear() {
  Object.assign(form, { type: '', actor: '', subject: '', from: '', to: '' })
  void router.push({ query: {} })
}

const filterByDocument = (documentId: string) => router.push({ query: { documentId } })
const goTo = (n: number) => router.push({ query: { ...route.query, page: String(n) } })
</script>

<template>
  <section class="audit">
    <header class="head rise">
      <p class="kicker mono">Admin</p>
      <h1>Audit trail</h1>
      <p class="muted">Everything that happened, newest first. Email addresses and comment text aren't kept.</p>
    </header>

    <form class="filters rise" style="--i: 1" data-test="audit-filters" @submit.prevent="apply">
      <UiField label="What">
        <select v-model="form.type" data-test="audit-type">
          <option value="">Anything</option>
          <option v-for="t in AUDIT_TYPES" :key="t" :value="t">{{ t }}</option>
        </select>
      </UiField>
      <UiField label="Done by"><input v-model="form.actor" placeholder="username or email" data-test="audit-actor" /></UiField>
      <UiField label="About user"><input v-model="form.subject" placeholder="username or email" data-test="audit-subject" /></UiField>
      <UiField label="From"><input v-model="form.from" type="datetime-local" /></UiField>
      <UiField label="Before"><input v-model="form.to" type="datetime-local" /></UiField>
      <div class="actions">
        <UiButton type="submit" variant="primary" :busy="busy">Filter</UiButton>
        <UiButton variant="ghost" @click="clear">Clear</UiButton>
      </div>
    </form>

    <p v-if="q('documentId')" class="muted active-filter">
      Showing one document only. <a href="#" @click.prevent="clear">Show everything</a>
    </p>
    <UiAlert v-if="error">{{ error }}</UiAlert>
    <p v-if="!page && !error" class="muted">Loading…</p>
    <UiEmpty v-else-if="page && page.content.length === 0">Nothing matches these filters.</UiEmpty>
    <ol v-else-if="page" class="trail" data-test="audit-events">
      <li v-for="e in page.content" :key="e.eventId" class="entry" :data-type="e.type">
        <time class="mono when" :datetime="e.occurredAt">{{ formatDateTime(e.occurredAt) }}</time>
        <UiTag>{{ e.type }}</UiTag>
        <span class="what">{{ describeAudit(e, names.of) }}</span>
        <a v-if="e.documentId && !q('documentId')" href="#" class="doc mono" @click.prevent="filterByDocument(e.documentId)">
          this document's history
        </a>
      </li>
    </ol>

    <nav v-if="page && page.totalPages > 1" class="pager" aria-label="Pages">
      <UiButton size="sm" :disabled="page.page === 0" @click="goTo(page.page - 1)">Newer</UiButton>
      <span class="mono muted">page {{ page.page + 1 }} of {{ page.totalPages }}</span>
      <UiButton size="sm" :disabled="page.page + 1 >= page.totalPages" @click="goTo(page.page + 1)">Older</UiButton>
    </nav>
  </section>
</template>

<style scoped>
.audit { display: flex; flex-direction: column; gap: 1.25rem; }
.kicker { font-size: 0.72rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--accent-ink); margin-bottom: 0.3rem; }
.filters {
  display: grid; gap: 0.9rem; align-items: end;
  grid-template-columns: repeat(auto-fill, minmax(170px, 1fr));
  padding: 1rem; background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius);
}
.actions { display: flex; gap: 0.5rem; }
.trail { list-style: none; margin: 0; padding: 0; border-top: 1px solid var(--rule); }
.entry {
  display: grid; grid-template-columns: 11rem auto 1fr auto; gap: 0.75rem; align-items: center;
  padding: 0.6rem 0.25rem; border-bottom: 1px solid var(--rule);
}
.when { font-size: 0.75rem; color: var(--muted); }
.doc { font-size: 0.72rem; }
.pager { display: flex; gap: 0.75rem; align-items: center; justify-content: center; }
@media (max-width: 720px) {
  .entry { grid-template-columns: 1fr; gap: 0.3rem; }
}
</style>
