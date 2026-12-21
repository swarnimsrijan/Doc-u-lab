<script setup lang="ts">
/** Sign-in and sign-up share this page: a notebook page on the left, the form card on the right. */
defineProps<{ title: string }>()
defineEmits<{ submit: [] }>()
</script>

<template>
  <div class="auth">
    <section class="intro rise" aria-hidden="true">
      <p class="kicker mono">Doc-u-lab · notebook</p>
      <p class="headline">Write it down <em>together</em>, in real time.</p>
      <div class="sample">
        <span>## Experiment log</span>
        <span>Hypothesis: shared notes beat email threads<i class="caret" style="--who: var(--live)"><b>alice</b></i></span>
        <span>Result: <i class="caret late" style="--who: var(--accent)"><b>bob</b></i></span>
      </div>
    </section>
    <form class="card rise" style="--i: 2" @submit.prevent="$emit('submit')">
      <h1>{{ title }}</h1>
      <slot />
      <footer class="foot"><slot name="footer" /></footer>
    </form>
  </div>
</template>

<style scoped>
.auth {
  display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(320px, 420px);
  gap: clamp(1.5rem, 5vw, 5rem); align-items: center; min-height: calc(100vh - 9rem);
  max-width: 1100px; margin: 0 auto;
}
@media (max-width: 860px) {
  .auth { grid-template-columns: 1fr; min-height: 0; }
  .intro { display: none; }
}
.kicker { font-size: 0.72rem; letter-spacing: 0.12em; text-transform: uppercase; color: var(--accent-ink); }
.headline {
  font: 500 clamp(2.3rem, 1.4rem + 3vw, 3.8rem)/1.02 var(--font-display);
  letter-spacing: -0.025em; margin: 0.8rem 0 1.8rem; max-width: 14ch;
}
.headline em { font-style: italic; color: var(--accent); }
.sample {
  display: flex; flex-direction: column; gap: 0.35rem; max-width: 34rem;
  font: 0.9rem/1.6 var(--font-mono); color: var(--ink-soft);
  padding: 1rem 1.2rem; background: var(--sheet); border: 1px solid var(--rule);
  border-left: 3px solid var(--accent); border-radius: var(--radius); box-shadow: var(--shadow-sheet);
}
.caret { position: relative; display: inline-block; width: 2px; height: 1.1em; vertical-align: text-bottom; margin-left: 1px; }
.caret::before { content: ''; position: absolute; inset: 0; background: var(--who); animation: blink 1.1s steps(1) infinite; }
.caret b {
  position: absolute; bottom: 100%; left: -1px; padding: 0.05rem 0.3rem; border-radius: 3px 3px 3px 0;
  background: var(--who); color: #fff; font: 600 0.6rem/1.3 var(--font-mono); font-style: normal;
}
.late::before { animation-delay: 0.55s; }
@keyframes blink { 50% { opacity: 0.15; } }

.card {
  display: flex; flex-direction: column; gap: 1rem;
  padding: clamp(1.4rem, 3vw, 2.2rem); background: var(--sheet);
  border: 1px solid var(--rule); border-radius: var(--radius-lg); box-shadow: var(--shadow-lift);
}
.card :deep(button[type='submit']) { margin-top: 0.3rem; }
.foot { font-size: 0.9rem; color: var(--muted); border-top: 1px dashed var(--rule); padding-top: 0.9rem; }
</style>
