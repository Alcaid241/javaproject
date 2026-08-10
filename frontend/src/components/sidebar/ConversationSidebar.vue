<!-- 文件职责：实现 components\sidebar\ConversationSidebar.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { useRouter } from 'vue-router'
import type { ConversationPreview } from '../../types/chat'

const router = useRouter()

defineProps<{
  conversations: ConversationPreview[]
}>()

const emit = defineEmits<{
  create: []
  select: [id: string]
  pin: [id: string, pinned: boolean]
  delete: [id: string]
}>()
</script>

<template>
  <aside class="starmap-sidebar hidden w-72 shrink-0 flex-col px-4 py-5 lg:flex">
    <div class="mb-8 flex items-center gap-3 px-1">
      <div class="brand-mark brand-mark-small">
        ✦
      </div>
      <div class="min-w-0">
        <h1 class="truncate text-base font-semibold leading-5 text-white">星图</h1>
        <p class="truncate text-sm text-stone-500">知识图谱助手</p>
      </div>
    </div>

    <button class="mb-5 flex w-full items-center justify-center gap-2 rounded-2xl border border-cyan-400/20 bg-cyan-400/10 px-4 py-3 text-sm font-medium text-cyan-100 shadow-sm transition hover:bg-cyan-400/15" @click="emit('create')">
      <span class="text-lg leading-none">+</span>
      新建会话
    </button>

    <button class="mb-5 flex w-full items-center gap-3 rounded-2xl border border-white/7 bg-white/3 px-3 py-3 text-left text-stone-500 transition hover:border-cyan-300/15 hover:bg-cyan-300/6 hover:text-cyan-100" @click="router.push('/knowledge/documents')">
      <span class="flex h-8 w-8 items-center justify-center rounded-xl border border-cyan-300/12 bg-cyan-300/6 text-cyan-300">◇</span>
      <span>
        <span class="block text-sm font-medium">知识库文档</span>
        <span class="mt-0.5 block text-xs text-stone-700">上传与图谱解析</span>
      </span>
    </button>

    <div class="min-h-0 flex-1 space-y-2 overflow-y-auto pr-1">
      <p class="px-2 pb-1 text-xs font-medium uppercase tracking-[0.2em] text-stone-600">探索记录</p>
      <div
        v-for="conversation in conversations"
        :key="conversation.id"
        class="group flex w-full items-center gap-1 rounded-2xl px-2 py-1.5 transition"
        :class="
          conversation.active
            ? 'border border-cyan-300/15 bg-cyan-300/8 text-cyan-50 shadow-sm'
            : 'text-stone-500 hover:bg-white/5 hover:text-stone-200'
        "
      >
        <button class="min-w-0 flex-1 px-1 py-1.5 text-left" @click="emit('select', conversation.id)">
          <span class="flex items-center gap-1.5">
            <span v-if="conversation.pinned" class="shrink-0 text-[11px] text-cyan-300/70" title="已置顶">◆</span>
            <span class="block truncate text-sm font-medium">{{ conversation.title }}</span>
          </span>
          <span class="mt-1 block truncate text-xs" :class="conversation.active ? 'text-cyan-300/60' : 'text-stone-700'">
            {{ conversation.summary }}
          </span>
        </button>
        <div class="flex shrink-0 items-center opacity-50 transition group-hover:opacity-100 group-focus-within:opacity-100">
          <button
            class="rounded-lg px-1.5 py-1 text-xs text-stone-500 hover:bg-cyan-300/10 hover:text-cyan-200"
            :title="conversation.pinned ? '取消置顶' : '置顶会话'"
            :aria-label="conversation.pinned ? '取消置顶' : '置顶会话'"
            @click.stop="emit('pin', conversation.id, !conversation.pinned)"
          >{{ conversation.pinned ? '◇' : '◆' }}</button>
          <button
            class="rounded-lg px-1.5 py-1 text-xs text-stone-600 hover:bg-red-300/10 hover:text-red-300"
            title="删除会话"
            aria-label="删除会话"
            @click.stop="emit('delete', conversation.id)"
          >×</button>
        </div>
      </div>
    </div>

    <div class="mt-5 rounded-2xl border border-cyan-200/10 bg-cyan-200/5 p-3 text-xs leading-5 text-stone-600">
      ✦ 每一段探索都安全保存在你的星图中
    </div>
  </aside>
</template>
