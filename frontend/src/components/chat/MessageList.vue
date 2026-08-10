<!-- 文件职责：实现 components\chat\MessageList.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import type { ChatMessage } from '../../types/chat'
import EmptyState from './EmptyState.vue'
import MessageBubble from './MessageBubble.vue'

const props = defineProps<{
  messages: ChatMessage[]
  errorMessage: string
}>()

const listRef = ref<HTMLElement | null>(null)

watch(
  () => props.messages.map(message => `${message.id}:${message.content}:${message.status}`).join('|'),
  async () => {
    await nextTick()
    listRef.value?.scrollTo({
      top: listRef.value.scrollHeight,
      behavior: 'smooth',
    })
  },
)
</script>

<template>
  <div ref="listRef" class="starmap-chat-bg min-h-0 flex-1 overflow-y-auto">
    <EmptyState v-if="messages.length === 0" />

    <div v-else class="mx-auto flex w-full max-w-5xl flex-col gap-8 px-4 pb-32 pt-10 sm:px-6 lg:px-8">
      <div
        v-if="errorMessage"
        class="rounded-2xl border border-red-100 bg-red-50 px-4 py-3 text-sm leading-6 text-red-700"
      >
        {{ errorMessage }}
      </div>

      <MessageBubble v-for="message in messages" :key="message.id" :message="message" />
    </div>
  </div>
</template>
