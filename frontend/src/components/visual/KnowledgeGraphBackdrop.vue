<!-- 文件职责：实现 components\visual\KnowledgeGraphBackdrop.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
withDefaults(defineProps<{
  subtle?: boolean
}>(), {
  subtle: false,
})

const nodes = [
  { x: 8, y: 24, r: 1.4, label: '线索' },
  { x: 22, y: 12, r: 1.1, label: '主题' },
  { x: 37, y: 29, r: 1.8, label: '知识' },
  { x: 55, y: 15, r: 1.2, label: '观点' },
  { x: 72, y: 27, r: 1.6, label: '关系' },
  { x: 91, y: 13, r: 1.1, label: '指南' },
  { x: 14, y: 59, r: 1.2, label: '信息' },
  { x: 31, y: 72, r: 1.5, label: '概念' },
  { x: 49, y: 52, r: 2.1, label: '星图' },
  { x: 68, y: 67, r: 1.3, label: '答案' },
  { x: 86, y: 52, r: 1.5, label: '探索' },
  { x: 93, y: 82, r: 1.1, label: '服务' },
  { x: 51, y: 88, r: 1.1, label: '问答' },
  { x: 7, y: 88, r: 0.9, label: '记录' },
]

const edges = [
  [0, 1], [0, 2], [0, 6], [1, 2], [1, 3], [2, 3], [2, 7], [2, 8],
  [3, 4], [3, 8], [4, 5], [4, 8], [4, 10], [6, 7], [6, 13], [7, 8],
  [7, 12], [8, 9], [8, 10], [8, 12], [9, 10], [9, 12], [10, 11], [11, 12],
]

// Ambient pages use a few local constellation strokes instead of the dense
// knowledge-network topology used by the graph page.
const ambientEdges = [
  [0, 1], [1, 2], [2, 3],
  [4, 5], [4, 10], [10, 11],
  [6, 7], [7, 8], [8, 9], [9, 12],
]

let starSeed = 20260731
function seededRandom() {
  starSeed = (starSeed * 1664525 + 1013904223) % 4294967296
  return starSeed / 4294967296
}

const backgroundStars = Array.from({ length: 168 }, (_, index) => ({
  x: seededRandom() * 100,
  y: seededRandom() * 100,
  r: 0.035 + seededRandom() * 0.12,
  opacity: 0.22 + seededRandom() * 0.72,
  delay: -(seededRandom() * 15),
  duration: 9 + seededRandom() * 10,
  index,
}))

const graphX = (x: number) => x * 1.6
</script>

<template>
  <div class="knowledge-graph" :class="{ 'knowledge-graph-subtle': subtle }" aria-hidden="true">
    <svg viewBox="0 0 160 100" preserveAspectRatio="xMidYMid slice">
      <defs>
        <filter id="graphGlow" x="-100%" y="-100%" width="300%" height="300%">
          <feGaussianBlur stdDeviation="1.2" result="blur" />
          <feMerge><feMergeNode in="blur" /><feMergeNode in="SourceGraphic" /></feMerge>
        </filter>
        <linearGradient id="edgeGradient" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="#6366f1" />
          <stop offset="52%" stop-color="#7dd3fc" />
          <stop offset="100%" stop-color="#a855f7" />
        </linearGradient>
      </defs>

      <g class="random-stars">
        <circle
          v-for="star in backgroundStars"
          :key="`star-${star.index}`"
          :cx="graphX(star.x)"
          :cy="star.y"
          :r="star.r"
          :style="{
            opacity: star.opacity,
            animationDelay: `${star.delay}s`,
            animationDuration: `${star.duration}s`,
          }"
        />
      </g>

      <g class="graph-edges">
        <line
          v-for="(edge, index) in (subtle ? ambientEdges : edges)"
          :key="`edge-${index}`"
          :x1="graphX(nodes[edge[0]].x)"
          :y1="nodes[edge[0]].y"
          :x2="graphX(nodes[edge[1]].x)"
          :y2="nodes[edge[1]].y"
          :style="{ animationDelay: `${(index % 8) * -0.55}s` }"
        />
      </g>

      <g v-for="(node, index) in nodes" :key="node.label" class="graph-node" :style="{ animationDelay: `${index * -0.4}s` }">
        <circle class="node-halo" :cx="graphX(node.x)" :cy="node.y" :r="node.r * (subtle ? 0.42 : 1.05)" />
        <circle
          class="node-core"
          :cx="graphX(node.x)"
          :cy="node.y"
          :r="node.r * (subtle ? 0.105 : 0.36)"
          :style="{ animationDelay: `${index * -0.73}s` }"
          filter="url(#graphGlow)"
        />
      </g>

    </svg>
  </div>
</template>
