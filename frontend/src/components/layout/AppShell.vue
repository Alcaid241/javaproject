<!-- 文件职责：实现 components\layout\AppShell.vue 对应的界面展示、交互和状态衔接。 -->
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { createAgentTask,getAgentTask,waitForAgentTask,cancelAgentTask,streamAgentEvents,type AgentTaskDetails,type AgentTaskEvent } from '../../api/agent'
import { clearConversationContext } from '../../api/memory'
import {
  createConversation,
  deleteConversation,
  getConversationMessages,
  listConversations,
  setConversationPinned,
  type Conversation,
} from '../../api/conversation'
import { useAuthStore } from '../../stores/auth'
import type { ChatMessage, ConversationPreview } from '../../types/chat'
import { formatCurrentTime } from '../../utils/format'
import ChatComposer from '../chat/ChatComposer.vue'
import ChatHeader from '../chat/ChatHeader.vue'
import MessageList from '../chat/MessageList.vue'
import AgentExecutionPanel from '../chat/AgentExecutionPanel.vue'
import ConversationSidebar from '../sidebar/ConversationSidebar.vue'
import KnowledgeGraphBackdrop from '../visual/KnowledgeGraphBackdrop.vue'

const authStore = useAuthStore()
const router = useRouter()
const memoryId = ref<number | null>(null)
const isSending = ref(false)
const isLoadingConversations = ref(true)
const errorMessage = ref('')
const abortController = ref<AbortController | null>(null)
const conversationRecords = ref<Conversation[]>([])
const currentTask = ref<AgentTaskDetails|null>(null)
const taskEvents = ref<AgentTaskEvent[]>([])
const currentTaskId = ref<string|null>(null)

function activeConversationKey() {
  return `active_conversation_${authStore.user?.id ?? 'anonymous'}`
}

function rememberActiveConversation(conversationId: number) {
  localStorage.setItem(activeConversationKey(), String(conversationId))
}

const conversations = computed<ConversationPreview[]>(() => [
  ...[...conversationRecords.value]
    .sort((left, right) => Number(right.pinned) - Number(left.pinned)
      || new Date(right.updatedAt).getTime() - new Date(left.updatedAt).getTime())
    .map(conversation => ({
    id: String(conversation.id),
    title: conversation.title,
    summary: conversation.id === memoryId.value && isSending.value ? 'AI 正在生成回复' : '已保存至当前账号',
    active: conversation.id === memoryId.value,
    pinned: conversation.pinned,
  })),
])

function welcomeMessage(): ChatMessage {
  return {
    id: crypto.randomUUID(),
    role: 'assistant',
    content: '你好，我是星图。无论是知识探索、复杂问题还是全新的想法，都可以告诉我。',
    createdAt: formatCurrentTime(),
    status: 'done',
  }
}

const messages = ref<ChatMessage[]>([welcomeMessage()])

async function loadConversations() {
  isLoadingConversations.value = true
  errorMessage.value = ''

  try {
    conversationRecords.value = await listConversations()

    if (conversationRecords.value.length === 0) {
      await handleCreateConversation()
    } else {
      const rememberedId = Number(localStorage.getItem(activeConversationKey()))
      const remembered = conversationRecords.value.find(item => item.id === rememberedId)
      memoryId.value = remembered?.id ?? conversationRecords.value[0].id
      rememberActiveConversation(memoryId.value)
      await loadMessages(memoryId.value)
    }
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '会话加载失败'
  } finally {
    isLoadingConversations.value = false
  }
}

async function loadMessages(conversationId: number) {
  const history = await getConversationMessages(conversationId)
  messages.value = history.length > 0
    ? history.map(item => ({
        id: crypto.randomUUID(),
        role: item.role,
        content: item.content,
        createdAt: '',
        status: 'done',
      }))
    : [welcomeMessage()]
  await restoreAgentTask(conversationId)
}

async function restoreAgentTask(conversationId: number) {
  const taskId = localStorage.getItem(`agent_task_${conversationId}`)
  if (!taskId) {
    currentTask.value = null
    taskEvents.value = []
    currentTaskId.value = null
    return
  }
  try {
    currentTaskId.value = taskId
    currentTask.value = await getAgentTask(taskId)
    taskEvents.value = []
    if (['CREATED', 'RUNNING'].includes(currentTask.value.status)) {
      void pollRestoredTask(taskId)
    }
  } catch {
    localStorage.removeItem(`agent_task_${conversationId}`)
    currentTask.value = null
    currentTaskId.value = null
  }
}

async function pollRestoredTask(taskId: string) {
  while (currentTaskId.value === taskId) {
    await new Promise(resolve => setTimeout(resolve, 1200))
    const task = await getAgentTask(taskId).catch(() => null)
    if (!task || currentTaskId.value !== taskId) return
    currentTask.value = task
    if (!['CREATED', 'RUNNING'].includes(task.status)) return
  }
}

async function handleCreateConversation() {
  if (isSending.value) {
    handleStop()
  }

  const conversation = await createConversation()
  conversationRecords.value.unshift(conversation)
  memoryId.value = conversation.id
  rememberActiveConversation(conversation.id)
  messages.value = [welcomeMessage()]
  currentTask.value = null
  currentTaskId.value = null
  taskEvents.value = []
}

async function handleSelectConversation(id: string) {
  if (isSending.value) {
    handleStop()
  }

  isLoadingConversations.value = true
  errorMessage.value = ''

  try {
    memoryId.value = Number(id)
    rememberActiveConversation(memoryId.value)
    await loadMessages(memoryId.value)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '消息记录加载失败'
  } finally {
    isLoadingConversations.value = false
  }
}

async function handlePinConversation(id: string, pinned: boolean) {
  errorMessage.value = ''
  try {
    const updated = await setConversationPinned(Number(id), pinned)
    const index = conversationRecords.value.findIndex(item => item.id === updated.id)
    if (index >= 0) conversationRecords.value[index] = updated
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '会话置顶操作失败'
  }
}

async function handleDeleteConversation(id: string) {
  const conversationId = Number(id)
  const target = conversationRecords.value.find(item => item.id === conversationId)
  if (!target || !window.confirm(`确定删除“${target.title}”吗？该会话的聊天记录将一并删除。`)) return
  if (conversationId === memoryId.value && isSending.value) await handleStop()
  errorMessage.value = ''
  try {
    await deleteConversation(conversationId)
    localStorage.removeItem(`agent_task_${conversationId}`)
    conversationRecords.value = conversationRecords.value.filter(item => item.id !== conversationId)
    if (conversationId !== memoryId.value) return
    if (conversationRecords.value.length === 0) {
      localStorage.removeItem(activeConversationKey())
      await handleCreateConversation()
      return
    }
    const next = conversations.value[0]
    memoryId.value = Number(next.id)
    rememberActiveConversation(memoryId.value)
    await loadMessages(memoryId.value)
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '会话删除失败'
  }
}

async function handleSend(content: string) {
  const message = content.trim()

  if (!message || isSending.value || memoryId.value === null) {
    return
  }

  errorMessage.value = ''

  const userMessage: ChatMessage = {
    id: crypto.randomUUID(),
    role: 'user',
    content: message,
    createdAt: formatCurrentTime(),
    status: 'done',
  }

  const assistantMessage: ChatMessage = {
    id: crypto.randomUUID(),
    role: 'assistant',
    content: '',
    createdAt: formatCurrentTime(),
    status: 'streaming',
  }

  messages.value.push(userMessage, assistantMessage)
  const assistantMessageId = assistantMessage.id
  isSending.value = true
  abortController.value = new AbortController()

  try {
    const created=await createAgentTask(memoryId.value,message)
    currentTaskId.value=created.taskId;taskEvents.value=[]
    localStorage.setItem(`agent_task_${memoryId.value}`,created.taskId)
    currentTask.value=await getAgentTask(created.taskId)
    const taskSignal=abortController.value.signal
    void streamAgentEvents(created.taskId,taskSignal,event=>{
      if(event.type==='ANSWER_CHUNK'){
        const currentMessage=messages.value.find(item=>item.id===assistantMessageId)
        const chunk=typeof event.data.chunk==='string'?event.data.chunk:''
        if(currentMessage&&chunk)currentMessage.content+=chunk
      }else{
        taskEvents.value.push(event)
      }
      if (['SKILL_COMPLETED', 'STEP_FAILED', 'ANSWER_GENERATING'].includes(event.type)) {
        void getAgentTask(created.taskId).then(task => {
          if (currentTaskId.value === created.taskId) currentTask.value = task
        }).catch(() => undefined)
      }
    }).catch(error=>{
      if(!(error instanceof DOMException&&error.name==='AbortError')){
        console.warn('Agent event stream ended unexpectedly; task polling continues.',error)
      }
    })
    currentTask.value=await waitForAgentTask(created.taskId,taskSignal)
    abortController.value?.abort('task reached terminal state')

    const currentMessage = messages.value.find(item => item.id === assistantMessageId)

    if (!currentMessage) {
      return
    }

    currentMessage.content=currentTask.value.finalAnswer||currentTask.value.error||''
    const finalContent = currentMessage.content.trim()

    if (!finalContent) {
      currentMessage.content = '本次没有收到有效回复，请稍后重试。'
      currentMessage.status = 'error'
      errorMessage.value = '本次没有收到有效回复，请稍后重试。'
    } else {
      currentMessage.status = 'done'
    }
  } catch (error) {
    const currentMessage = messages.value.find(item => item.id === assistantMessageId)

    if (!currentMessage) {
      return
    }

    if (error instanceof DOMException && error.name === 'AbortError') {
      currentMessage.status = 'stopped'

      if (!currentMessage.content.trim()) {
        currentMessage.content = '已停止生成。'
      }
    } else {
      const text = error instanceof Error ? error.message : '聊天请求失败，请检查后端服务是否已启动。'
      currentMessage.content = text
      currentMessage.status = 'error'
      errorMessage.value = text
    }
  } finally {
    isSending.value = false
    abortController.value = null
  }
}

async function handleStop() {
  abortController.value?.abort()
  if(currentTaskId.value) await cancelAgentTask(currentTaskId.value).catch(()=>undefined)
}

async function handleClear() {
  if (isSending.value) {
    handleStop()
  }

  errorMessage.value = ''
  if (memoryId.value === null) return
  try {
    await clearConversationContext(memoryId.value)
    messages.value = [welcomeMessage()]
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '上下文清空失败'
  }
}

async function handleLogout() {
  if (isSending.value) {
    handleStop()
  }
  await authStore.logout()
  await router.replace('/login')
}

onMounted(loadConversations)
</script>

<template>
  <main class="chat-cosmos conversation-cosmos flex h-screen overflow-hidden text-stone-100">
    <KnowledgeGraphBackdrop subtle />
    <ConversationSidebar
      :conversations="conversations"
      @create="handleCreateConversation"
      @select="handleSelectConversation"
      @pin="handlePinConversation"
      @delete="handleDeleteConversation"
    />

    <section class="flex min-w-0 flex-1 flex-col">
      <ChatHeader
        title="有问题，问星图"
        :subtitle="isLoadingConversations ? '正在连接星图...' : isSending ? '星图正在为你寻找答案...' : '连接信息 · 理解知识 · 探索答案'"
        :disabled-clear="messages.length === 0"
        :nickname="authStore.user?.nickname"
        @clear="handleClear"
        @logout="handleLogout"
      />
      <AgentExecutionPanel :task="currentTask" :events="taskEvents" :running="isSending" @cancel="handleStop" />
      <MessageList :messages="messages" :error-message="errorMessage" />
      <ChatComposer
        :is-sending="isSending || isLoadingConversations || memoryId === null"
        @send="handleSend"
        @stop="handleStop"
      />
    </section>
  </main>
</template>
