<!-- 文件职责：实现 views\KnowledgeDocumentsView.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  cancelKnowledgeDocument,
  deleteKnowledgeDocument,
  listKnowledgeDocuments,
  reparseKnowledgeDocument,
  uploadKnowledgeDocument,
} from '../api/knowledge'
import KnowledgeSidebar from '../components/knowledge/KnowledgeSidebar.vue'
import KnowledgeGraphBackdrop from '../components/visual/KnowledgeGraphBackdrop.vue'
import { useAuthStore } from '../stores/auth'
import type { DocumentParseStatus, KnowledgeDocument } from '../types/knowledge'

const MAX_FILE_SIZE = 30 * 1024 * 1024
const ALLOWED_EXTENSIONS = ['pdf']

const router = useRouter()
const authStore = useAuthStore()
const fileInput = ref<HTMLInputElement | null>(null)
const isDragging = ref(false)
const validationMessage = ref('')
const documents = ref<KnowledgeDocument[]>([])
const pollingTimer = ref<ReturnType<typeof setInterval> | null>(null)
const deletingDocumentId = ref('')
const cancellingDocumentId = ref('')
const reparsingDocumentId = ref('')

const completedDocuments = computed(() => documents.value.filter(item => item.status === 'completed'))
const totalEntities = computed(() => completedDocuments.value.reduce((total, item) => total + (item.entities ?? 0), 0))
const totalRelations = computed(() => completedDocuments.value.reduce((total, item) => total + (item.relations ?? 0), 0))
const processingStatuses: DocumentParseStatus[] = ['queued', 'parsing', 'extracting', 'writing_graph', 'cancelling']
const activeCount = computed(() => documents.value.filter(item => processingStatuses.includes(item.status)).length)

function fileExtension(name: string) {
  return name.split('.').pop()?.toLowerCase() ?? ''
}

function formatSize(bytes: number) {
  if (bytes < 1024 * 1024) {
    return `${Math.max(1, Math.round(bytes / 1024))} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function statusLabel(status: DocumentParseStatus) {
  return {
    queued: '等待解析',
    parsing: '解析文档',
    extracting: '抽取知识',
    writing_graph: '写入图谱',
    completed: '已完成',
    failed: '解析失败',
    cancelling: '正在取消',
    cancelled: '已取消',
    deleting: '正在删除',
  }[status]
}

function openFilePicker() {
  fileInput.value?.click()
}

async function receiveFiles(fileList: FileList | File[]) {
  validationMessage.value = ''
  const accepted: File[] = []
  const rejected: string[] = []

  Array.from(fileList).forEach(file => {
    const extension = fileExtension(file.name)
    if (!ALLOWED_EXTENSIONS.includes(extension)) {
      rejected.push(`${file.name}（格式不支持）`)
    } else if (file.size > MAX_FILE_SIZE) {
      rejected.push(`${file.name}（超过 30 MB）`)
    } else {
      accepted.push(file)
    }
  })

  if (rejected.length > 0) {
    validationMessage.value = `未加入：${rejected.join('、')}`
  }

  await Promise.all(accepted.map(async file => {
    const temporaryId = crypto.randomUUID()
    const document: KnowledgeDocument = {
      id: temporaryId,
      name: file.name,
      size: file.size,
      type: fileExtension(file.name).toUpperCase(),
      status: 'queued',
      progress: 0,
      uploadedAt: new Intl.DateTimeFormat('zh-CN', {
        month: '2-digit',
        day: '2-digit',
        hour: '2-digit',
        minute: '2-digit',
      }).format(new Date()),
    }
    documents.value.unshift(document)

    try {
      const uploaded = await uploadKnowledgeDocument(file)
      const index = documents.value.findIndex(item => item.id === temporaryId)
      if (index >= 0) documents.value[index] = uploaded
    } catch (error) {
      const current = documents.value.find(item => item.id === temporaryId)
      if (current) {
        current.status = 'failed'
        current.error = error instanceof Error ? error.message : '上传失败'
      }
    }
  }))
  ensurePolling()
}

function handleDrop(event: DragEvent) {
  isDragging.value = false
  if (event.dataTransfer?.files.length) {
    receiveFiles(event.dataTransfer.files)
  }
}

async function refreshDocuments(showError = false) {
  try {
    documents.value = await listKnowledgeDocuments()
    if (validationMessage.value.startsWith('状态同步失败：')) {
      validationMessage.value = ''
    }
  } catch (error) {
    const message = error instanceof Error ? error.message : '文档列表加载失败'
    validationMessage.value = showError ? message : `状态同步失败：${message}`
  }
}

function ensurePolling() {
  if (pollingTimer.value) return
  pollingTimer.value = setInterval(async () => {
    if (documents.value.some(item => processingStatuses.includes(item.status) || item.status === 'deleting')) {
      await refreshDocuments()
    }
  }, 1500)
}

async function removeDocument(document: KnowledgeDocument) {
  const confirmed = window.confirm(
    `确定删除“${document.name}”吗？\n\n上传文件、解析分段以及仅由该文档产生的知识图谱数据都会被永久删除。`,
  )
  if (!confirmed) return

  deletingDocumentId.value = document.id
  validationMessage.value = ''
  try {
    await deleteKnowledgeDocument(document.id)
    document.status = 'deleting'
    ensurePolling()
  } catch (error) {
    validationMessage.value = error instanceof Error ? error.message : '删除失败'
  } finally {
    deletingDocumentId.value = ''
  }
}

async function cancelDocument(document: KnowledgeDocument) {
  cancellingDocumentId.value = document.id
  validationMessage.value = ''
  try {
    const updated = await cancelKnowledgeDocument(document.id)
    const index = documents.value.findIndex(item => item.id === document.id)
    if (index >= 0) documents.value[index] = updated
  } catch (error) {
    validationMessage.value = error instanceof Error ? error.message : '取消失败'
  } finally {
    cancellingDocumentId.value = ''
  }
}

async function reparseDocument(document: KnowledgeDocument) {
  reparsingDocumentId.value = document.id
  validationMessage.value = ''
  try {
    const updated = await reparseKnowledgeDocument(document.id)
    const index = documents.value.findIndex(item => item.id === document.id)
    if (index >= 0) documents.value[index] = updated
    ensurePolling()
  } catch (error) {
    validationMessage.value = error instanceof Error ? error.message : '重新解析失败'
  } finally {
    reparsingDocumentId.value = ''
  }
}

function viewGraph(document: KnowledgeDocument) {
  router.push({
    name: 'knowledge-graph',
    query: { documentId: document.id },
  })
}

async function logout() {
  await authStore.logout()
  await router.replace('/login')
}

onMounted(async () => {
  await refreshDocuments(true)
  ensurePolling()
})

onBeforeUnmount(() => {
  if (pollingTimer.value) clearInterval(pollingTimer.value)
})
</script>

<template>
  <main class="chat-cosmos knowledge-cosmos flex h-screen overflow-hidden text-stone-100">
    <KnowledgeGraphBackdrop subtle />
    <KnowledgeSidebar />

    <section class="flex min-w-0 flex-1 flex-col overflow-hidden">
      <header class="glass-header flex min-h-20 shrink-0 items-center justify-between px-5 sm:px-8">
        <div>
          <div class="flex items-center gap-2">
            <button class="text-stone-500 transition hover:text-cyan-300 lg:hidden" @click="router.push('/chat')">←</button>
            <h2 class="text-lg font-semibold text-white">知识库文档</h2>
          </div>
          <p class="mt-1 text-sm text-stone-500">上传资料，解析实体与关系，构建专属知识星图</p>
        </div>
        <div class="flex items-center gap-3">
          <div class="hidden text-right sm:block">
            <p class="text-sm text-stone-300">{{ authStore.user?.nickname }}</p>
            <p class="text-xs text-stone-600">知识管理员</p>
          </div>
          <button class="rounded-xl border border-white/8 bg-white/4 px-3 py-2 text-xs text-stone-400 transition hover:border-cyan-300/20 hover:text-cyan-200" @click="logout">
            退出
          </button>
        </div>
      </header>

      <div class="knowledge-page min-h-0 flex-1 overflow-y-auto px-4 py-6 sm:px-7 lg:px-10">
        <div class="mx-auto max-w-6xl">
          <section class="mb-6 grid gap-3 sm:grid-cols-3">
            <article class="knowledge-stat-card">
              <p class="text-xs text-stone-500">已解析文档</p>
              <div class="mt-3 flex items-end justify-between"><strong>{{ completedDocuments.length }}</strong><span>份</span></div>
            </article>
            <article class="knowledge-stat-card">
              <p class="text-xs text-stone-500">知识实体</p>
              <div class="mt-3 flex items-end justify-between"><strong>{{ totalEntities }}</strong><span>个节点</span></div>
            </article>
            <article class="knowledge-stat-card">
              <p class="text-xs text-stone-500">关系连接</p>
              <div class="mt-3 flex items-end justify-between"><strong>{{ totalRelations }}</strong><span>条边</span></div>
            </article>
          </section>

          <section class="knowledge-panel p-4 sm:p-6">
            <div
              class="knowledge-dropzone"
              :class="{ 'knowledge-dropzone-active': isDragging }"
              @click="openFilePicker"
              @dragenter.prevent="isDragging = true"
              @dragover.prevent="isDragging = true"
              @dragleave.prevent="isDragging = false"
              @drop.prevent="handleDrop"
            >
              <input
                ref="fileInput"
                class="hidden"
                type="file"
                multiple
                accept=".pdf"
                @change="event => receiveFiles((event.target as HTMLInputElement).files ?? [])"
              />
              <div class="knowledge-upload-icon">
                <span>↑</span>
                <i></i>
              </div>
              <h3 class="mt-5 text-base font-semibold text-cyan-50">将银行年报 PDF 拖入这片星域</h3>
              <p class="mt-2 text-sm text-stone-500">或点击选择 PDF，支持批量上传</p>
              <div class="mt-5 flex flex-wrap justify-center gap-2">
                <span class="knowledge-file-chip">银行年报 PDF</span>
                <span class="knowledge-file-chip">单文件 ≤ 30 MB</span>
              </div>
            </div>
            <p v-if="validationMessage" class="mt-3 rounded-xl border border-red-400/15 bg-red-400/8 px-4 py-3 text-sm text-red-200">
              {{ validationMessage }}
            </p>
          </section>

          <section class="mt-6 knowledge-panel">
            <div class="flex items-center justify-between border-b border-white/7 px-5 py-4 sm:px-6">
              <div>
                <h3 class="text-sm font-semibold text-stone-100">解析任务</h3>
                <p class="mt-1 text-xs text-stone-600">{{ activeCount ? `${activeCount} 个任务正在处理` : '文档解析记录' }}</p>
              </div>
              <span v-if="activeCount" class="knowledge-live-badge"><i></i>知识抽取中</span>
            </div>

            <div v-if="documents.length" class="divide-y divide-white/6">
              <article v-for="document in documents" :key="document.id" class="group px-5 py-5 sm:px-6">
                <div class="flex items-start gap-4">
                  <div class="knowledge-document-icon">{{ document.type.slice(0, 3) }}</div>
                  <div class="min-w-0 flex-1">
                    <div class="flex flex-wrap items-start justify-between gap-2">
                      <div class="min-w-0">
                        <h4 class="truncate text-sm font-medium text-stone-200">{{ document.name }}</h4>
                        <p class="mt-1 text-xs text-stone-600">{{ formatSize(document.size) }} · {{ document.uploadedAt }}</p>
                      </div>
                      <div class="flex items-center gap-3">
                        <span class="knowledge-status" :data-status="document.status">{{ statusLabel(document.status) }}</span>
                        <button
                          v-if="['completed', 'failed', 'cancelled'].includes(document.status)"
                          class="rounded-lg border border-cyan-300/15 bg-cyan-300/5 px-2.5 py-1.5 text-xs text-cyan-200/75 transition hover:border-cyan-300/30 hover:text-cyan-100 disabled:cursor-not-allowed disabled:opacity-35"
                          :disabled="reparsingDocumentId === document.id"
                          title="使用当前版本的知识提取规则重新解析"
                          @click="reparseDocument(document)"
                        >
                          {{ reparsingDocumentId === document.id ? '提交中…' : '重新解析' }}
                        </button>
                        <button
                          class="rounded-lg border border-red-400/15 bg-red-400/5 px-2.5 py-1.5 text-xs text-red-300/70 transition hover:border-red-300/30 hover:bg-red-400/10 hover:text-red-200 disabled:cursor-not-allowed disabled:opacity-35"
                          :disabled="document.status === 'deleting' || deletingDocumentId === document.id"
                          title="删除文档及其知识图谱数据"
                          @click="removeDocument(document)"
                        >
                          {{ deletingDocumentId === document.id ? '删除中…' : '删除文档' }}
                        </button>
                        <button
                          v-if="processingStatuses.includes(document.status) && document.status !== 'cancelling'"
                          class="rounded-lg border border-white/10 bg-white/5 px-2.5 py-1.5 text-xs text-stone-400 transition hover:border-cyan-300/25 hover:text-cyan-200 disabled:opacity-40"
                          :disabled="cancellingDocumentId === document.id"
                          @click="cancelDocument(document)"
                        >
                          {{ cancellingDocumentId === document.id ? '提交中…' : '取消解析' }}
                        </button>
                      </div>
                    </div>

                    <div v-if="processingStatuses.includes(document.status)" class="mt-4">
                      <div class="mb-2 flex justify-between text-xs text-stone-600">
                        <span>{{ document.progress < 35 ? '解析文档结构' : document.progress < 72 ? '抽取实体与关系' : '写入知识图谱' }}</span>
                        <span>
                          <template v-if="document.status === 'extracting' && document.chunks">
                            正在处理第 {{ document.currentChunk || (document.processedChunks || 0) + 1 }}/{{ document.chunks }} 段 ·
                          </template>
                          {{ document.progress }}%
                        </span>
                      </div>
                      <div class="knowledge-progress"><i :style="{ width: `${document.progress}%` }"></i></div>
                    </div>

                    <div v-if="document.status === 'completed'" class="mt-4 flex flex-wrap gap-x-5 gap-y-2 text-xs text-stone-500">
                      <span><b>{{ document.chunks }}</b> 文档分段</span>
                      <span><b>{{ document.entities }}</b> 实体节点</span>
                      <span><b>{{ document.relations }}</b> 关系连接</span>
                      <button class="ml-auto text-cyan-400/75 transition hover:text-cyan-300" @click="viewGraph(document)">查看解析结果 →</button>
                    </div>
                    <p v-if="document.status === 'failed'" class="mt-3 text-xs text-red-300/80">{{ document.error || '解析失败，请检查后端服务和文档内容' }}</p>
                  </div>
                </div>
              </article>
            </div>

            <div v-else class="flex min-h-44 flex-col items-center justify-center px-6 text-center">
              <span class="text-2xl text-cyan-300/30">◇</span>
              <p class="mt-3 text-sm text-stone-500">还没有解析任务</p>
              <p class="mt-1 text-xs text-stone-700">上传第一份资料，点亮你的知识星图</p>
            </div>
          </section>

          <p class="mt-4 text-center text-xs text-stone-700">实体与关系均保留原始文档和文本分段来源，便于后续核验</p>
        </div>
      </div>
    </section>
  </main>
</template>
