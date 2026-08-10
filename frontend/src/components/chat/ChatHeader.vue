<!-- 文件职责：实现 components\chat\ChatHeader.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
defineProps<{
  title: string
  subtitle: string
  disabledClear: boolean
  nickname?: string
}>()

const emit = defineEmits<{
  clear: []
  logout: []
}>()
</script>

<template>
  <header class="glass-header flex h-18 shrink-0 items-center justify-between px-4 sm:px-6">
    <div class="flex min-w-0 items-center gap-3">
      <button class="flex h-10 w-10 items-center justify-center rounded-2xl border border-cyan-200/15 bg-white/5 text-stone-300 shadow-sm lg:hidden">
        ☰
      </button>
      <div class="min-w-0">
        <h2 class="truncate text-lg font-semibold tracking-tight text-cyan-50">{{ title }}</h2>
        <p class="truncate text-sm text-stone-500">{{ subtitle }}</p>
      </div>
    </div>

    <div class="flex items-center gap-2">
      <span class="hidden rounded-full border border-cyan-300/15 bg-cyan-300/5 px-3 py-1 text-xs font-medium text-cyan-300 sm:inline-flex">
        在线
      </span>
      <span v-if="nickname" class="hidden text-sm text-stone-400 sm:inline">{{ nickname }}</span>
      <button
        class="rounded-xl border border-cyan-200/10 bg-white/5 px-3 py-2 text-sm text-stone-400 shadow-sm transition hover:bg-white/10 disabled:cursor-not-allowed disabled:opacity-40"
        :disabled="disabledClear"
        @click="emit('clear')"
      >
        清空
      </button>
      <button
        class="rounded-xl border border-cyan-200/10 bg-white/5 px-3 py-2 text-sm text-stone-400 shadow-sm transition hover:bg-white/10"
        @click="emit('logout')"
      >
        退出
      </button>
    </div>
  </header>
</template>
