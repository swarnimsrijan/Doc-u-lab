<script setup lang="ts">
import type { ShareRole } from '../../api/types'

/** Editor or Reader; owners can't be granted through sharing. */
defineProps<{ label: string; name?: string }>()
const model = defineModel<ShareRole>({ required: true })
</script>

<template>
  <select v-model="model" :name="name" :aria-label="label">
    <option value="EDITOR">Editor</option>
    <option value="READER">Reader</option>
  </select>
</template>
