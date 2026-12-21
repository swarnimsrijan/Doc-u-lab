<template>
  <p class="empty"><slot /></p>
</template>

<style scoped>
.empty {
  padding: 1rem; text-align: center; color: var(--muted); font-size: 0.9rem;
  border: 1px dashed var(--rule-strong); border-radius: var(--radius);
}
</style>
