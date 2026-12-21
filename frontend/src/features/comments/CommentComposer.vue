<script setup lang="ts">
import { ref } from 'vue'
import type { CommentType } from '../../api/types'
import { UiButton } from '../../shared/ui'
import { COMMENT_TYPES } from './thread'

const props = defineProps<{ busy: boolean; send: (text: string, type: CommentType) => Promise<boolean> }>()

const text = ref('')
const type = ref<CommentType>('SUGGESTION')

async function submit() {
  if (await props.send(text.value.trim(), type.value)) text.value = ''
}
</script>

<template>
  <form class="composer" data-test="comment-composer" @submit.prevent="submit">
    <label class="sr-only" for="comment-text">Comment</label>
    <textarea id="comment-text" v-model="text" name="comment" rows="3" maxlength="5000" required
              placeholder="Leave a note for everyone…" />
    <div class="bar">
      <label class="sr-only" for="comment-type">Comment type</label>
      <select id="comment-type" v-model="type" name="comment-type">
        <option v-for="t in COMMENT_TYPES" :key="t.id" :value="t.id">{{ t.label }}</option>
      </select>
      <UiButton type="submit" variant="primary" size="sm" :busy="busy">Comment</UiButton>
    </div>
  </form>
</template>

<style scoped>
.composer { display: flex; flex-direction: column; gap: 0.45rem; }
.bar { display: flex; justify-content: space-between; gap: 0.5rem; }
.bar select { font-size: 0.85rem; padding: 0.3rem 0.5rem; }
</style>
