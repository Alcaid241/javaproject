<!-- 文件职责：实现 components\chat\ChatComposer.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { nextTick, ref } from 'vue'

const props = defineProps<{
  isSending: boolean
}>()

const emit = defineEmits<{
  send: [content: string]
  stop: []
}>()

const input = ref('')
const textareaRef = ref<HTMLTextAreaElement | null>(null)

function handleSend() {
  const content = input.value.trim()

  if (!content || props.isSending) {
    return
  }

  emit('send', content)
  input.value = ''
  resetHeight()
}

function handleStop() {
  emit('stop')
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key !== 'Enter' || event.shiftKey) {
    return
  }

  event.preventDefault()
  handleSend()
}

async function resizeTextarea() {
  await nextTick()

  const textarea = textareaRef.value

  if (!textarea) {
    return
  }

  textarea.style.height = 'auto'
  textarea.style.height = `${Math.min(textarea.scrollHeight, 160)}px`
}

function resetHeight() {
  const textarea = textareaRef.value

  if (textarea) {
    textarea.style.height = 'auto'
  }
}
</script>

<template>
  <footer class="shrink-0 bg-transparent px-4 py-3 sm:px-6">
    <div class="mx-auto max-w-5xl">
      <div class="glass-composer rounded-3xl p-2 transition focus-within:border-cyan-300/35 focus-within:ring-4 focus-within:ring-cyan-300/5">
        <textarea
          ref="textareaRef"
          v-model="input"
          class="max-h-32 min-h-12 w-full resize-none rounded-2xl border-0 bg-transparent px-4 py-2.5 text-sm leading-6 text-stone-100 outline-none placeholder:text-stone-600 disabled:cursor-not-allowed disabled:text-stone-600"
          :disabled="isSending"
          placeholder="向星图提问..."
          rows="2"
          @input="resizeTextarea"
          @keydown="handleKeydown"
        ></textarea>

        <div class="flex items-center justify-between gap-3 px-2 pb-1">
          <p class="hidden text-xs text-stone-600 sm:block">
            {{ isSending ? 'AI 正在生成回复，可以点击停止中断。' : 'Enter 发送，Shift + Enter 换行。' }}
          </p>
          <div class="ml-auto flex items-center gap-2">
            <button
              class="rounded-xl px-3 py-2 text-sm text-stone-500 transition hover:bg-white/5 disabled:opacity-40"
              :disabled="!isSending"
              @click="handleStop"
            >
              停止
            </button>
            <button
              class="rounded-xl bg-gradient-to-r from-cyan-500 to-sky-500 px-5 py-2 text-sm font-medium text-black shadow-sm transition hover:from-cyan-400 hover:to-sky-400 disabled:from-stone-700 disabled:to-stone-700 disabled:text-stone-500 disabled:shadow-none"
              :disabled="!input.trim() || isSending"
              @click="handleSend"
            >
              {{ isSending ? '发送中' : '发送' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </footer>
</template>
