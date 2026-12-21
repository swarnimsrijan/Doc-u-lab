<script setup lang="ts">
import type { ConnectionState } from '../../collab/CollabClient'
import type { Peer } from '../../collab/presence'
import { UiAvatar } from '../../shared/ui'

/** Who else is here, whether the live session is connected, and whether typing is saved. */
defineProps<{ peers: Peer[]; connection: ConnectionState; saveText: string; saveFailed: boolean }>()
</script>

<template>
  <div class="status">
    <span :class="['save', { failed: saveFailed }]" data-test="save-status" aria-live="polite">{{ saveText }}</span>
    <span class="right">
      <span v-if="peers.length" class="peers" data-test="presence" :aria-label="`${peers.length} other ${peers.length === 1 ? 'person' : 'people'} here`">
        <UiAvatar v-for="p in peers" :key="p.clientId" :name="p.name" :color="p.color" size="sm" />
      </span>
      <span :class="['pill', connection]"><span class="dot" aria-hidden="true" /><span data-test="connection">{{ connection }}</span></span>
    </span>
  </div>
</template>

<style scoped>
.status {
  display: flex; justify-content: space-between; align-items: center; gap: 0.75rem; flex-wrap: wrap;
  padding: 0.5rem 0.9rem; border-bottom: 1px solid var(--rule); background: var(--paper);
  font: 0.75rem/1 var(--font-mono);
}
.save { color: var(--muted); }
.save.failed { color: var(--danger); }
.right { display: flex; align-items: center; gap: 0.7rem; }
.peers { display: flex; }
.peers > * + * { margin-left: -0.35rem; }
.pill {
  display: inline-flex; align-items: center; gap: 0.4rem; padding: 0.3rem 0.55rem; border-radius: 999px;
  letter-spacing: 0.08em; text-transform: uppercase; background: var(--paper-deep); color: var(--muted);
}
.dot { width: 0.45rem; height: 0.45rem; border-radius: 50%; background: currentColor; }
.live { background: var(--live-wash); color: var(--live); }
.live .dot { animation: pulse 2s var(--ease) infinite; }
.connecting, .reconnecting { background: var(--warn-wash); color: var(--warn); }
.closed { background: var(--danger-wash); color: var(--danger); }
@keyframes pulse {
  0% { box-shadow: 0 0 0 0 color-mix(in srgb, var(--live) 55%, transparent); }
  70%, 100% { box-shadow: 0 0 0 6px transparent; }
}
</style>
