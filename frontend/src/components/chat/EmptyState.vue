<!-- 文件职责：实现 components\chat\EmptyState.vue 对应的界面展示、交互和状态衔接。 -->
<template>
  <div class="flex flex-1 items-center justify-center px-6 py-12">
    <div class="relative max-w-lg text-center">
      <div class="mini-constellation mx-auto mb-8">
        <span class="mini-node node-a"></span>
        <span class="mini-node node-b"></span>
        <span class="mini-node node-c"></span>
        <span class="mini-node node-d"></span>
        <span class="mini-link link-a"></span>
        <span class="mini-link link-b"></span>
        <span class="mini-link link-c"></span>
        <div class="brand-mark absolute left-1/2 top-1/2 -translate-x-1/2 -translate-y-1/2">✦</div>
      </div>
      <p class="mb-3 text-xs font-semibold uppercase tracking-[0.3em] text-cyan-500">Knowledge Graph Intelligence</p>
      <h3 class="mb-3 text-3xl font-semibold tracking-tight text-cyan-50">有问题，问星图</h3>
      <p class="text-sm leading-7 text-stone-500">
        知识、灵感与复杂问题，都可以从一个问题开始探索。
      </p>
    </div>
  </div>
</template>
