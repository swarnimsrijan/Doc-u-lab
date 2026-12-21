<script setup lang="ts">
import AppHeader from './AppHeader.vue'
</script>

<template>
  <AppHeader />
  <main class="page">
    <RouterView />
  </main>
</template>

<style scoped>
.page { max-width: 1440px; margin: 0 auto; padding: clamp(1rem, 3vw, 2rem); }
</style>
