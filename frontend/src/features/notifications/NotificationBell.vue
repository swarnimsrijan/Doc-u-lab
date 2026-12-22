<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { AppNotification } from '../../api/types'
import { formatRelative } from '../../shared/format'
import { UiButton, UiEmpty } from '../../shared/ui'
import { badge, describe, linkFor } from './describe'
import { inbox, loadLatest, markAllRead, markRead, startPolling, stopPolling } from './useNotifications'

const router = useRouter()
const open = ref(false)
const root = ref<HTMLElement | null>(null)
const count = computed(() => badge(inbox.unread))
const label = computed(() => (inbox.unread > 0 ? `Notifications, ${inbox.unread} unread` : 'Notifications'))

async function toggle() {
  open.value = !open.value
  if (open.value) await loadLatest()
}

async function go(n: AppNotification) {
  open.value = false
  await markRead(n)
  await router.push(linkFor(n))
}

function onKey(e: KeyboardEvent) {
  if (e.key === 'Escape') open.value = false
}
function onClick(e: MouseEvent) {
  if (open.value && root.value && !root.value.contains(e.target as Node)) open.value = false
}

onMounted(() => {
  startPolling()
  document.addEventListener('keydown', onKey)
  document.addEventListener('click', onClick)
})
onBeforeUnmount(() => {
  stopPolling()
  document.removeEventListener('keydown', onKey)
  document.removeEventListener('click', onClick)
})
</script>

<template>
  <div v-if="inbox.available" ref="root" class="bell-wrap" data-test="notifications">
    <button
      type="button"
      class="bell"
      :aria-label="label"
      :aria-expanded="open"
      aria-controls="notification-panel"
      data-test="notifications-bell"
      @click="toggle"
    >
      <svg viewBox="0 0 24 24" aria-hidden="true">
        <path d="M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15z" />
        <path d="M10 20.5a2 2 0 0 0 4 0" />
      </svg>
      <span v-if="count" class="badge" data-test="notifications-count">{{ count }}</span>
    </button>

    <section v-if="open" id="notification-panel" class="panel" aria-label="Notifications">
      <header class="panel-head">
        <h2>Notifications</h2>
        <UiButton v-if="inbox.unread > 0" variant="ghost" size="sm" data-test="notifications-read-all" @click="markAllRead">
          Mark all read
        </UiButton>
      </header>
      <p v-if="inbox.loading && !inbox.items.length" class="hint">Loading…</p>
      <UiEmpty v-else-if="!inbox.items.length">Nothing yet. Shares, comments and mentions show up here.</UiEmpty>
      <ul v-else class="list">
        <li v-for="n in inbox.items" :key="n.notificationId">
          <button type="button" :class="['item', { unread: !n.read }]" data-test="notification" @click="go(n)">
            <span class="dot" aria-hidden="true" />
            <span class="text">
              <span class="what">{{ describe(n) }}</span>
              <span v-if="n.excerpt" class="excerpt">{{ n.excerpt }}</span>
              <time class="when" :datetime="n.createdAt">{{ formatRelative(n.createdAt) }}</time>
            </span>
            <span v-if="!n.read" class="sr-only">(unread)</span>
          </button>
        </li>
      </ul>
    </section>
  </div>
</template>

<style scoped>
.bell-wrap { position: relative; }
.bell {
  position: relative; display: grid; place-items: center;
  width: 2rem; height: 2rem; border: 1px solid transparent; border-radius: var(--radius);
  background: transparent; color: var(--ink-soft); cursor: pointer;
}
.bell:hover { border-color: var(--rule); color: var(--ink); }
.bell:focus-visible { outline: 2px solid var(--focus); outline-offset: 2px; }
.bell svg { width: 1.15rem; height: 1.15rem; fill: none; stroke: currentColor; stroke-width: 1.6; stroke-linecap: round; stroke-linejoin: round; }
.badge {
  position: absolute; top: -0.2rem; right: -0.25rem; min-width: 1.05rem; padding: 0 0.25rem;
  border-radius: 999px; background: var(--accent); color: var(--on-accent);
  font: 600 0.62rem/1.05rem var(--font-mono); text-align: center;
}
.panel {
  position: absolute; right: 0; top: calc(100% + 0.5rem); z-index: 20;
  width: min(22rem, calc(100vw - 2rem)); max-height: 26rem; overflow: auto;
  background: var(--sheet); border: 1px solid var(--rule); border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lift);
}
.panel-head {
  position: sticky; top: 0; display: flex; justify-content: space-between; align-items: center;
  padding: 0.6rem 0.8rem; background: var(--sheet); border-bottom: 1px solid var(--rule);
}
.panel-head h2 { margin: 0; font: italic 600 1rem/1 var(--font-display); }
.hint { padding: 0.8rem; color: var(--muted); font-size: 0.85rem; }
.list { list-style: none; margin: 0; padding: 0; }
.item {
  display: flex; gap: 0.6rem; width: 100%; padding: 0.65rem 0.8rem; text-align: left;
  background: none; border: 0; border-bottom: 1px solid var(--rule); color: var(--ink-soft); cursor: pointer;
  font: inherit;
}
.item:hover { background: var(--paper-deep); }
.item:focus-visible { outline: 2px solid var(--focus); outline-offset: -2px; }
.item.unread { color: var(--ink); background: var(--accent-wash); }
.dot { flex: none; width: 0.45rem; height: 0.45rem; margin-top: 0.4rem; border-radius: 50%; }
.unread .dot { background: var(--accent); }
.text { display: grid; gap: 0.2rem; min-width: 0; }
.what { font-size: 0.85rem; line-height: 1.35; }
.excerpt {
  overflow: hidden; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical;
  color: var(--muted); font-size: 0.8rem; line-height: 1.35;
}
.when { color: var(--muted); font: 0.7rem/1 var(--font-mono); }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
