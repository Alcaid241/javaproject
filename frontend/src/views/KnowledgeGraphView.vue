<!-- 文件职责：实现 views\KnowledgeGraphView.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { deleteKnowledgeGraphNode, getKnowledgeGraph, listKnowledgeDocuments } from '../api/knowledge'
import KnowledgeSidebar from '../components/knowledge/KnowledgeSidebar.vue'
import KnowledgeGraphBackdrop from '../components/visual/KnowledgeGraphBackdrop.vue'
import { useAuthStore } from '../stores/auth'
import type { KnowledgeDocument, KnowledgeGraphData, KnowledgeGraphNode } from '../types/knowledge'

const router = useRouter()
const route = useRoute()
const authStore = useAuthStore()
const graph = ref<KnowledgeGraphData>({ nodes: [], edges: [], documentCount: 0, entityCount: 0, relationCount: 0 })
const documents = ref<KnowledgeDocument[]>([])
const selectedDocumentId = ref('')
const selectedNodeId = ref('')
const isolateSelectedPath = ref(false)
const search = ref('')
const zoom = ref(1)
const loading = ref(true)
const errorMessage = ref('')
const deletingNode = ref(false)
const graphCanvas = ref<SVGSVGElement | null>(null)
const draggingNodeId = ref('')
const positions = ref<Record<string, { x: number; y: number; vx: number; vy: number }>>({})
let animationFrame = 0
let graphRefreshTimer: ReturnType<typeof setInterval> | undefined
let simulationGeneration = 0

const typeLabels: Record<string, string> = {
  DOCUMENT: '来源文档',
  BANK: '银行',
  REPORTING_PERIOD: '报告年度',
  METRIC: '指标',
  METRIC_VALUE: '指标数值',
}

const searchMatchedNodes = computed(() => {
  const keyword = search.value.trim().toLowerCase()
  if (!keyword) return graph.value.nodes
  return graph.value.nodes.filter(node =>
    node.label.toLowerCase().includes(keyword)
    || node.type.toLowerCase().includes(keyword)
    || node.description.toLowerCase().includes(keyword),
  )
})

const selectedNode = computed(() => graph.value.nodes.find(node => node.id === selectedNodeId.value) ?? null)
const chainSourceEdges = computed(() => {
  const semantic = graph.value.edges.filter(edge => edge.type !== 'MENTIONS')
  return semantic.length > 0 ? semantic : graph.value.edges
})

const isMetricValueEdge = (type: string) => type === 'OF_METRIC' || type === 'HAS_VALUE'
const isDocumentValueEdge = (type: string) => type === 'REPORTS' || type === 'CONTAINS_FACT'
const isDocumentBankEdge = (type: string) => type === 'PUBLISHED' || type === 'PUBLISHED_BY'

const selectedEdges = computed(() => selectedNode.value
  ? graph.value.edges.filter(edge => edge.source === selectedNode.value?.id || edge.target === selectedNode.value?.id)
  : [],
)

/**
 * 点亮一条完整的指标事实链，但不从文档继续扩散到无关指标：
 * 银行 -> 文档 -> 指标值 -> 指标，同时包含文档 -> 报告年度。
 */
const highlightedEdgeIds = computed(() => {
  const selected = selectedNode.value
  if (!selected) return new Set<string>()

  const edges = chainSourceEdges.value
  const highlighted = new Set<string>()
  const documentIds = new Set<string>()
  const valueIds = new Set<string>()

  const include = (edge: (typeof edges)[number]) => {
    highlighted.add(edge.id)
  }
  const otherEnd = (edge: (typeof edges)[number], nodeId: string) =>
    edge.source === nodeId ? edge.target : edge.source

  if (selected.type === 'METRIC') {
    edges
      .filter(edge => isMetricValueEdge(edge.type) && (edge.source === selected.id || edge.target === selected.id))
      .forEach(edge => {
        include(edge)
        valueIds.add(otherEnd(edge, selected.id))
      })
  } else if (selected.type === 'METRIC_VALUE') {
    valueIds.add(selected.id)
  } else if (selected.type === 'DOCUMENT') {
    documentIds.add(selected.id)
  } else if (selected.type === 'BANK') {
    edges
      .filter(edge => isDocumentBankEdge(edge.type) && (edge.source === selected.id || edge.target === selected.id))
      .forEach(edge => {
        include(edge)
        documentIds.add(otherEnd(edge, selected.id))
      })
  } else if (selected.type === 'REPORTING_PERIOD') {
    edges
      .filter(edge => edge.type === 'FOR_PERIOD' && (edge.source === selected.id || edge.target === selected.id))
      .forEach(edge => {
        include(edge)
        documentIds.add(otherEnd(edge, selected.id))
      })
  } else {
    edges
      .filter(edge => edge.source === selected.id || edge.target === selected.id)
      .forEach(include)
    return highlighted
  }

  // 从选中的指标值反查来源文档。
  for (const valueId of valueIds) {
    edges
      .filter(edge => isDocumentValueEdge(edge.type) && (edge.source === valueId || edge.target === valueId))
      .forEach(edge => {
        include(edge)
        documentIds.add(otherEnd(edge, valueId))
      })
  }

  const expandAllDocumentValues = ['DOCUMENT', 'BANK', 'REPORTING_PERIOD'].includes(selected.type)
  for (const documentId of documentIds) {
    edges
      .filter(edge =>
        (edge.source === documentId || edge.target === documentId)
        && (isDocumentBankEdge(edge.type) || edge.type === 'FOR_PERIOD'),
      )
      .forEach(include)

    if (expandAllDocumentValues) {
      edges
        .filter(edge => isDocumentValueEdge(edge.type) && (edge.source === documentId || edge.target === documentId))
        .forEach(edge => {
          include(edge)
          valueIds.add(otherEnd(edge, documentId))
        })
    }
  }

  // 每个已选指标值都补齐其指标定义关系。
  for (const valueId of valueIds) {
    edges
      .filter(edge => isMetricValueEdge(edge.type) && (edge.source === valueId || edge.target === valueId))
      .forEach(include)
  }

  return highlighted
})

const visibleNodes = computed(() => {
  if (!isolateSelectedPath.value || !selectedNode.value) return searchMatchedNodes.value
  const nodeIds = new Set<string>([selectedNode.value.id])
  highlightedEdgeIds.value.forEach(edgeId => {
    const edge = chainSourceEdges.value.find(candidate => candidate.id === edgeId)
    if (edge) {
      nodeIds.add(edge.source)
      nodeIds.add(edge.target)
    }
  })
  return graph.value.nodes.filter(node => nodeIds.has(node.id))
})

const visibleNodeIds = computed(() => new Set(visibleNodes.value.map(node => node.id)))
const visibleEdges = computed(() => graph.value.edges.filter(edge =>
  visibleNodeIds.value.has(edge.source) && visibleNodeIds.value.has(edge.target),
))
const semanticEdges = computed(() => visibleEdges.value.filter(edge => edge.type !== 'MENTIONS'))
const displayEdges = computed(() => semanticEdges.value.length > 0 ? semanticEdges.value : visibleEdges.value)

const degreeMap = computed(() => {
  const result = new Map<string, number>()
  displayEdges.value.forEach(edge => {
    result.set(edge.source, (result.get(edge.source) ?? 0) + 1)
    result.set(edge.target, (result.get(edge.target) ?? 0) + 1)
  })
  return result
})

function nodePosition(id: string) {
  return positions.value[id] ?? { x: 500, y: 325, vx: 0, vy: 0 }
}

function nodeClass(node: KnowledgeGraphNode) {
  return `graph-visual-node graph-visual-node-${node.type.toLowerCase()}`
}

function nodeRadius(node: KnowledgeGraphNode) {
  const degree = degreeMap.value.get(node.id) ?? 0
  return Math.min(node.type === 'DOCUMENT' ? 13 : 16, 6.5 + Math.sqrt(degree + 1) * 2.1)
}

function hashText(value: string) {
  let hash = 2166136261
  for (let index = 0; index < value.length; index += 1) {
    hash ^= value.charCodeAt(index)
    hash = Math.imul(hash, 16777619)
  }
  return hash >>> 0
}

function startSimulation() {
  cancelAnimationFrame(animationFrame)
  const generation = ++simulationGeneration
  const nodes = visibleNodes.value
  const edges = displayEdges.value
  const previous = positions.value
  const next: typeof previous = {}

  nodes.forEach((node, index) => {
    const hash = hashText(node.id)
    const secondHash = hashText(`${node.id}:vertical`)
    next[node.id] = previous[node.id] ?? {
      x: 110 + (hash % 780) + (index % 5) * 2,
      y: 80 + (secondHash % 490),
      vx: 0,
      vy: 0,
    }
  })
  positions.value = next

  let iteration = 0
  const tick = () => {
    if (generation !== simulationGeneration || nodes.length === 0) return
    const state = positions.value
    const forces: Record<string, { x: number; y: number }> = {}
    nodes.forEach(node => { forces[node.id] = { x: 0, y: 0 } })

    for (let left = 0; left < nodes.length; left += 1) {
      const a = state[nodes[left].id]
      for (let right = left + 1; right < nodes.length; right += 1) {
        const b = state[nodes[right].id]
        let dx = b.x - a.x
        let dy = b.y - a.y
        const distanceSquared = Math.max(64, dx * dx + dy * dy)
        const distance = Math.sqrt(distanceSquared)
        dx /= distance
        dy /= distance
        const strength = Math.min(8, 1650 / distanceSquared)
        forces[nodes[left].id].x -= dx * strength
        forces[nodes[left].id].y -= dy * strength
        forces[nodes[right].id].x += dx * strength
        forces[nodes[right].id].y += dy * strength
      }
    }

    edges.forEach(edge => {
      const source = state[edge.source]
      const target = state[edge.target]
      if (!source || !target) return
      const dx = target.x - source.x
      const dy = target.y - source.y
      const distance = Math.max(1, Math.sqrt(dx * dx + dy * dy))
      const ideal = edge.type === 'MENTIONS' ? 155 : 105
      const strength = (distance - ideal) * (edge.type === 'MENTIONS' ? 0.002 : 0.008)
      forces[edge.source].x += (dx / distance) * strength
      forces[edge.source].y += (dy / distance) * strength
      forces[edge.target].x -= (dx / distance) * strength
      forces[edge.target].y -= (dy / distance) * strength
    })

    nodes.forEach(node => {
      const point = state[node.id]
      if (draggingNodeId.value !== node.id) {
        const degree = degreeMap.value.get(node.id) ?? 0
        const centerStrength = degree === 0 ? 0.006 : 0.0025
        let wallForceX = 0
        let wallForceY = 0
        if (point.x < 72) wallForceX = (72 - point.x) * 0.035
        if (point.x > 928) wallForceX = (928 - point.x) * 0.035
        if (point.y < 58) wallForceY = (58 - point.y) * 0.035
        if (point.y > 592) wallForceY = (592 - point.y) * 0.035

        point.vx = (
          point.vx
          + forces[node.id].x
          + (500 - point.x) * centerStrength
          + wallForceX
        ) * 0.84
        point.vy = (
          point.vy
          + forces[node.id].y
          + (325 - point.y) * centerStrength
          + wallForceY
        ) * 0.84
        point.x += point.vx
        point.y += point.vy
      }
    })
    positions.value = { ...state }
    iteration += 1
    if (iteration < 360) animationFrame = requestAnimationFrame(tick)
  }
  animationFrame = requestAnimationFrame(tick)
}

function resetLayout() {
  positions.value = {}
  zoom.value = 1
  startSimulation()
}

function graphPoint(event: PointerEvent) {
  const rect = graphCanvas.value?.getBoundingClientRect()
  if (!rect) return null
  const rawX = ((event.clientX - rect.left) / rect.width) * 1000
  const rawY = ((event.clientY - rect.top) / rect.height) * 650
  return {
    x: 500 + (rawX - 500) / zoom.value,
    y: 325 + (rawY - 325) / zoom.value,
  }
}

function beginNodeDrag(event: PointerEvent, nodeId: string) {
  draggingNodeId.value = nodeId
  ;(event.currentTarget as SVGGElement).setPointerCapture(event.pointerId)
}

function moveNode(event: PointerEvent) {
  if (!draggingNodeId.value) return
  const point = graphPoint(event)
  if (!point || !positions.value[draggingNodeId.value]) return
  positions.value[draggingNodeId.value] = { ...point, vx: 0, vy: 0 }
  positions.value = { ...positions.value }
}

function endNodeDrag() {
  draggingNodeId.value = ''
}

function edgeLabel(type: string) {
  return type === 'MENTIONS' ? '提及' : type.replaceAll('_', ' ')
}

async function loadGraph() {
  loading.value = true
  errorMessage.value = ''
  selectedNodeId.value = ''
  isolateSelectedPath.value = false
  try {
    graph.value = await getKnowledgeGraph(selectedDocumentId.value || undefined)
    await nextTick()
    startSimulation()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '知识图谱加载失败'
  } finally {
    loading.value = false
  }
}

async function deleteSelectedNode() {
  const node = selectedNode.value
  if (!node || deletingNode.value) return
  const warning = node.type === 'DOCUMENT'
    ? `删除文档节点“${node.label}”会同时删除原文件和该文档产生的全部知识，且无法恢复。确定继续吗？`
    : `确定删除节点“${node.label}”及其关联关系吗？此操作无法恢复。`
  if (!window.confirm(warning)) return

  deletingNode.value = true
  errorMessage.value = ''
  try {
    await deleteKnowledgeGraphNode(node.id, node.type)
    selectedNodeId.value = ''
    isolateSelectedPath.value = false
    if (node.type === 'DOCUMENT') {
      documents.value = documents.value.filter(document => `document:${document.id}` !== node.id)
      if (`document:${selectedDocumentId.value}` === node.id) selectedDocumentId.value = ''
    }
    await loadGraph()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '节点删除失败'
  } finally {
    deletingNode.value = false
  }
}

/**
 * 静默获取解析过程中新增的图谱数据。
 * 仅在返回内容发生变化时重绘，避免定时刷新造成加载遮罩闪烁和布局抖动。
 */
async function refreshGraphSilently() {
  try {
    const latestGraph = await getKnowledgeGraph(selectedDocumentId.value || undefined)
    if (JSON.stringify(latestGraph) === JSON.stringify(graph.value)) {
      return
    }
    graph.value = latestGraph
    await nextTick()
    startSimulation()
  } catch {
    // 后台刷新失败时保留当前图谱；显式加载仍会展示具体错误。
  }
}

function adjustZoom(delta: number) {
  zoom.value = Math.max(0.65, Math.min(1.8, Number((zoom.value + delta).toFixed(2))))
}

function clearSelection() {
  selectedNodeId.value = ''
  isolateSelectedPath.value = false
  nextTick(startSimulation)
}

function toggleSelectedPath() {
  if (!selectedNode.value) return
  isolateSelectedPath.value = !isolateSelectedPath.value
  nextTick(startSimulation)
}

async function logout() {
  await authStore.logout()
  await router.replace('/login')
}

onMounted(async () => {
  if (typeof route.query.documentId === 'string') {
    selectedDocumentId.value = route.query.documentId
  }
  try {
    documents.value = (await listKnowledgeDocuments()).filter(item => item.status === 'completed')
  } catch {
    documents.value = []
  }
  await loadGraph()
  graphRefreshTimer = setInterval(refreshGraphSilently, 5000)
})

watch(search, () => nextTick(startSimulation))
onBeforeUnmount(() => {
  if (graphRefreshTimer !== undefined) {
    clearInterval(graphRefreshTimer)
  }
  simulationGeneration += 1
  cancelAnimationFrame(animationFrame)
})
</script>

<template>
  <main class="chat-cosmos knowledge-cosmos flex h-screen overflow-hidden text-stone-100">
    <KnowledgeGraphBackdrop subtle />
    <KnowledgeSidebar active="graph" />

    <section class="flex min-w-0 flex-1 flex-col overflow-hidden">
      <header class="glass-header flex min-h-20 shrink-0 items-center justify-between px-5 sm:px-8">
        <div>
          <h2 class="text-lg font-semibold text-white">知识图谱</h2>
          <p class="mt-1 text-sm text-stone-500">探索文档中提取出的实体、关系与来源证据</p>
        </div>
        <div class="flex items-center gap-3">
          <span class="hidden text-sm text-stone-400 sm:inline">{{ authStore.user?.nickname }}</span>
          <button class="rounded-xl border border-white/8 bg-white/4 px-3 py-2 text-xs text-stone-400 transition hover:text-cyan-200" @click="logout">退出</button>
        </div>
      </header>

      <div class="knowledge-page min-h-0 flex-1 overflow-y-auto p-4 sm:p-6">
        <div class="mx-auto flex h-full min-h-[680px] max-w-[1500px] flex-col gap-4">
          <section class="grid gap-3 sm:grid-cols-3">
            <article class="knowledge-stat-card"><p class="text-xs text-stone-500">来源文档</p><div class="mt-3 flex items-end justify-between"><strong>{{ graph.documentCount }}</strong><span>份</span></div></article>
            <article class="knowledge-stat-card"><p class="text-xs text-stone-500">实体节点</p><div class="mt-3 flex items-end justify-between"><strong>{{ graph.entityCount }}</strong><span>个</span></div></article>
            <article class="knowledge-stat-card"><p class="text-xs text-stone-500">知识关系</p><div class="mt-3 flex items-end justify-between"><strong>{{ graph.relationCount }}</strong><span>条</span></div></article>
          </section>

          <section class="knowledge-graph-workspace min-h-0 flex-1">
            <div class="knowledge-graph-toolbar">
              <select v-model="selectedDocumentId" class="knowledge-toolbar-input" @change="loadGraph">
                <option value="">全部已解析文档</option>
                <option v-for="document in documents" :key="document.id" :value="document.id">{{ document.name }}</option>
              </select>
              <input v-model="search" class="knowledge-toolbar-input min-w-0 flex-1" placeholder="搜索实体、类型或说明..." />
              <div class="flex items-center gap-1">
                <button class="knowledge-zoom-button" @click="adjustZoom(-0.15)">−</button>
                <span class="w-12 text-center text-xs text-stone-600">{{ Math.round(zoom * 100) }}%</span>
                <button class="knowledge-zoom-button" @click="adjustZoom(0.15)">+</button>
                <button class="knowledge-zoom-button ml-1 text-[10px]" @click="resetLayout">重新布局</button>
              </div>
            </div>

            <div class="grid min-h-0 flex-1 lg:grid-cols-[minmax(0,1fr)_300px]">
              <div class="relative min-h-[520px] overflow-hidden">
                <div v-if="loading" class="absolute inset-0 z-10 grid place-items-center text-sm text-cyan-200/70">正在加载知识网络...</div>
                <div v-else-if="errorMessage" class="absolute inset-0 z-10 grid place-items-center px-8 text-center text-sm text-red-300">{{ errorMessage }}</div>
                <div v-else-if="visibleNodes.length === 0" class="absolute inset-0 z-10 grid place-items-center text-center">
                  <div><p class="text-2xl text-cyan-300/30">◇</p><p class="mt-3 text-sm text-stone-500">暂无可展示的知识图谱</p><p class="mt-1 text-xs text-stone-700">请先完成文档解析，或调整筛选条件</p></div>
                </div>

                <svg
                  ref="graphCanvas"
                  class="knowledge-graph-canvas"
                  viewBox="0 0 1000 650"
                  @click.self="clearSelection"
                  @pointermove="moveNode"
                  @pointerup="endNodeDrag"
                  @pointercancel="endNodeDrag"
                >
                  <defs>
                    <filter id="visualNodeGlow" x="-100%" y="-100%" width="300%" height="300%"><feGaussianBlur stdDeviation="3" result="blur" /><feMerge><feMergeNode in="blur" /><feMergeNode in="SourceGraphic" /></feMerge></filter>
                    <marker id="visualArrow" markerWidth="8" markerHeight="8" refX="7" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 Z" fill="rgba(125,211,252,.45)" /></marker>
                  </defs>
                  <g :transform="`translate(500 325) scale(${zoom}) translate(-500 -325)`">
                    <g v-for="edge in displayEdges" :key="edge.id" class="graph-visual-edge">
                      <line :x1="nodePosition(edge.source).x" :y1="nodePosition(edge.source).y" :x2="nodePosition(edge.target).x" :y2="nodePosition(edge.target).y" :class="{ 'graph-visual-edge-active': highlightedEdgeIds.has(edge.id) }" />
                      <text v-if="edge.type !== 'MENTIONS' && displayEdges.length < 45" :x="(nodePosition(edge.source).x + nodePosition(edge.target).x) / 2" :y="(nodePosition(edge.source).y + nodePosition(edge.target).y) / 2 - 5">{{ edgeLabel(edge.type) }}</text>
                    </g>
                    <g
                      v-for="node in visibleNodes"
                      :key="node.id"
                      :class="nodeClass(node)"
                      :transform="`translate(${nodePosition(node.id).x} ${nodePosition(node.id).y})`"
                      @click.stop="selectedNodeId = node.id"
                      @pointerdown.stop="beginNodeDrag($event, node.id)"
                    >
                      <circle class="graph-visual-node-halo" :r="nodeRadius(node) * 1.75" />
                      <circle class="graph-visual-node-core" :class="{ 'graph-visual-node-selected': selectedNodeId === node.id }" :r="nodeRadius(node)" filter="url(#visualNodeGlow)" />
                      <text class="graph-visual-node-label" :y="nodeRadius(node) + 16">{{ node.label.length > 12 ? `${node.label.slice(0, 12)}…` : node.label }}</text>
                    </g>
                  </g>
                </svg>
              </div>

              <aside class="knowledge-inspector">
                <template v-if="selectedNode">
                  <div class="flex items-start justify-between gap-3">
                    <div><span class="knowledge-node-type">{{ typeLabels[selectedNode.type] ?? selectedNode.type }}</span><h3 class="mt-3 text-lg font-semibold text-cyan-50">{{ selectedNode.label }}</h3></div>
                    <button class="text-stone-700 hover:text-stone-300" @click="clearSelection">×</button>
                  </div>
                  <p class="mt-4 text-sm leading-6 text-stone-400">{{ selectedNode.description || '暂无实体说明' }}</p>
                  <button
                    class="mt-5 w-full rounded-xl border border-cyan-300/20 bg-cyan-400/10 px-4 py-2.5 text-xs font-medium text-cyan-100 transition hover:border-cyan-200/40 hover:bg-cyan-400/15"
                    @click="toggleSelectedPath"
                  >
                    {{ isolateSelectedPath ? '显示完整图谱' : `单独展示此链路（${highlightedEdgeIds.size} 条关系）` }}
                  </button>
                  <dl v-if="Object.keys(selectedNode.properties ?? {}).length" class="mt-5 space-y-3">
                    <div v-for="(value, key) in selectedNode.properties" :key="key" class="knowledge-relation-card">
                      <dt class="text-[10px] uppercase tracking-widest text-stone-700">{{ key }}</dt>
                      <dd class="mt-1 break-words text-xs leading-5 text-cyan-100/75">{{ value || '—' }}</dd>
                    </div>
                  </dl>
                  <div v-if="selectedNode.documentName" class="mt-5"><p class="text-xs uppercase tracking-widest text-stone-700">来源</p><p class="mt-2 text-xs leading-5 text-stone-500">{{ selectedNode.documentName }}</p></div>
                  <div class="mt-6"><p class="text-xs uppercase tracking-widest text-stone-700">关联 · {{ selectedEdges.length }}</p>
                    <div class="mt-3 space-y-2">
                      <article v-for="edge in selectedEdges.slice(0, 8)" :key="edge.id" class="knowledge-relation-card">
                        <p class="text-xs font-medium text-cyan-200/80">{{ edgeLabel(edge.type) }}</p>
                        <p v-if="edge.evidence" class="mt-1 line-clamp-3 text-xs leading-5 text-stone-600">{{ edge.evidence }}</p>
                      </article>
                    </div>
                  </div>
                  <button
                    class="mt-6 w-full rounded-xl border border-red-400/20 bg-red-500/10 px-4 py-2.5 text-xs font-medium text-red-200 transition hover:border-red-300/40 hover:bg-red-500/15 disabled:cursor-not-allowed disabled:opacity-50"
                    :disabled="deletingNode"
                    @click="deleteSelectedNode"
                  >
                    {{ deletingNode ? '正在删除...' : '删除此节点' }}
                  </button>
                </template>
                <div v-else class="flex h-full min-h-64 flex-col items-center justify-center text-center"><span class="text-2xl text-cyan-300/25">✦</span><p class="mt-3 text-sm text-stone-500">选择一个节点</p><p class="mt-1 max-w-44 text-xs leading-5 text-stone-700">查看实体说明、来源文档和关系证据</p></div>
              </aside>
            </div>
          </section>
        </div>
      </div>
    </section>
  </main>
</template>
