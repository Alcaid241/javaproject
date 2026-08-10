<!-- 文件职责：实现 components\knowledge\KnowledgeSidebar.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { useRouter } from 'vue-router'

withDefaults(defineProps<{
  active?: 'documents' | 'graph' | 'operations'
}>(), {
  active: 'documents',
})

const router = useRouter()
</script>

<template>
  <aside class="starmap-sidebar hidden w-72 shrink-0 flex-col px-4 py-5 lg:flex">
    <div class="mb-8 flex items-center gap-3 px-1">
      <div class="brand-mark brand-mark-small">✦</div>
      <div class="min-w-0">
        <h1 class="truncate text-base font-semibold leading-5 text-white">星图</h1>
        <p class="truncate text-sm text-stone-500">知识图谱助手</p>
      </div>
    </div>

    <nav class="space-y-2">
      <button
        class="flex w-full items-center gap-3 rounded-2xl px-3 py-3 text-left text-stone-500 transition hover:bg-white/5 hover:text-stone-200"
        @click="router.push('/chat')"
      >
        <span class="flex h-8 w-8 items-center justify-center rounded-xl border border-white/8 bg-white/4">⌁</span>
        <span>
          <span class="block text-sm font-medium">智能对话</span>
          <span class="mt-0.5 block text-xs text-stone-700">返回星图问答</span>
        </span>
      </button>

      <button
        class="flex w-full items-center gap-3 rounded-2xl px-3 py-3 text-left transition"
        :class="active === 'documents' ? 'border border-cyan-300/15 bg-cyan-300/8 text-cyan-50 shadow-sm' : 'text-stone-500 hover:bg-white/5 hover:text-stone-200'"
        @click="router.push('/knowledge/documents')"
      >
        <span class="flex h-8 w-8 items-center justify-center rounded-xl border border-cyan-300/20 bg-cyan-300/10">◇</span>
        <span>
          <span class="block text-sm font-medium">知识库文档</span>
          <span class="mt-0.5 block text-xs text-cyan-300/60">上传与图谱解析</span>
        </span>
      </button>

      <button
        class="flex w-full items-center gap-3 rounded-2xl px-3 py-3 text-left transition"
        :class="active === 'graph' ? 'border border-cyan-300/15 bg-cyan-300/8 text-cyan-50 shadow-sm' : 'text-stone-500 hover:bg-white/5 hover:text-stone-200'"
        @click="router.push('/knowledge/graph')"
      >
        <span class="flex h-8 w-8 items-center justify-center rounded-xl border border-cyan-300/20 bg-cyan-300/10">✦</span>
        <span>
          <span class="block text-sm font-medium">知识图谱</span>
          <span class="mt-0.5 block text-xs" :class="active === 'graph' ? 'text-cyan-300/60' : 'text-stone-700'">节点与关系网络</span>
        </span>
      </button>
      <button
        class="flex w-full items-center gap-3 rounded-2xl px-3 py-3 text-left transition"
        :class="active === 'operations' ? 'border border-cyan-300/15 bg-cyan-300/8 text-cyan-50' : 'text-stone-500 hover:bg-white/5 hover:text-stone-200'"
        @click="router.push('/agent/operations')"
      >
        <span class="flex h-8 w-8 items-center justify-center rounded-xl border border-cyan-300/20 bg-cyan-300/10">◈</span>
        <span><span class="block text-sm font-medium">Agent 运行中心</span><span class="mt-0.5 block text-xs text-stone-700">Prompt 与 Reflection</span></span>
      </button>
    </nav>

    <div class="mt-8">
      <p class="px-2 pb-3 text-xs font-medium uppercase tracking-[0.2em] text-stone-600">处理流程</p>
      <ol class="space-y-4 px-2 text-xs text-stone-500">
        <li class="flex gap-3"><span class="knowledge-step">1</span><span class="pt-1">文档解析与分段</span></li>
        <li class="flex gap-3"><span class="knowledge-step">2</span><span class="pt-1">实体与关系抽取</span></li>
        <li class="flex gap-3"><span class="knowledge-step">3</span><span class="pt-1">写入知识图谱</span></li>
      </ol>
    </div>

    <div class="mt-auto rounded-2xl border border-cyan-200/10 bg-cyan-200/5 p-3 text-xs leading-5 text-stone-600">
      ✦ 原始文档与抽取结果会保留来源关联
    </div>
  </aside>
</template>
