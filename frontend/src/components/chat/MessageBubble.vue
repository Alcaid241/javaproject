<!-- 文件职责：实现 components\chat\MessageBubble.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { computed } from 'vue'
import MarkdownIt from 'markdown-it'
import type { ChatMessage } from '../../types/chat'

const props = defineProps<{
  message: ChatMessage
}>()

const markdown = new MarkdownIt({
  html: false,
  breaks: true,
  linkify: true,
  typographer: true,
})

const renderedContent = computed(() =>
  props.message.role === 'assistant'
    ? markdown.render(props.message.content)
    : '',
)
</script>

<template>
  <article class="flex gap-3" :class="message.role === 'user' ? 'justify-end' : 'justify-start'">
    <div
      v-if="message.role === 'assistant'"
      class="glass-avatar mt-1 flex h-9 w-9 shrink-0 items-center justify-center rounded-2xl text-sm font-semibold text-cyan-200"
    >
      ✦
    </div>

    <div class="max-w-[min(720px,calc(100%-3rem))]">
      <div
        class="rounded-3xl px-4 py-3 text-sm leading-7 shadow-sm"
        :class="[
          message.role === 'user'
            ? 'glass-message glass-message-user rounded-br-lg text-cyan-50'
            : 'glass-message glass-message-ai rounded-bl-lg text-stone-100',
          message.status === 'error' ? 'border-red-200 bg-red-50 text-red-700' : '',
          message.status === 'stopped' ? 'border-cyan-200 bg-cyan-50 text-cyan-800' : '',
        ]"
      >
        <div
          v-if="message.content && message.role === 'assistant'"
          class="markdown-body"
          v-html="renderedContent"
        ></div>
        <p v-else-if="message.content" class="whitespace-pre-wrap">{{ message.content }}</p>
        <div v-else class="flex items-center gap-1 py-1 text-slate-400">
          <span class="h-2 w-2 animate-bounce rounded-full bg-current [animation-delay:-0.2s]"></span>
          <span class="h-2 w-2 animate-bounce rounded-full bg-current [animation-delay:-0.1s]"></span>
          <span class="h-2 w-2 animate-bounce rounded-full bg-current"></span>
        </div>
        <p v-if="message.status === 'streaming' && !message.content" class="mt-2 text-xs text-slate-400">
          正在等待后端继续输出...
        </p>
      </div>

      <div
        class="mt-2 flex items-center gap-2 px-1 text-xs"
        :class="message.role === 'user' ? 'justify-end text-cyan-200/60' : 'justify-start text-stone-600'"
      >
        <span>{{ message.createdAt }}</span>
        <span v-if="message.status === 'streaming'" class="inline-flex items-center gap-1 text-cyan-500">
          <span class="h-1.5 w-1.5 animate-pulse rounded-full bg-cyan-500"></span>
          生成中
        </span>
        <span v-else-if="message.status === 'stopped'" class="text-cyan-600">已停止</span>
        <span v-else-if="message.status === 'error'" class="text-red-500">请求失败</span>
        <button v-if="message.role === 'assistant' && message.content" class="rounded-md px-1.5 py-0.5 transition hover:bg-slate-100 hover:text-slate-600">
          复制
        </button>
      </div>
    </div>

    <div
      v-if="message.role === 'user'"
      class="mt-1 flex h-9 w-9 shrink-0 items-center justify-center rounded-2xl bg-slate-900 text-sm font-semibold text-white shadow-sm"
    >
      我
    </div>
  </article>
</template>
