/** 文件职责：定义前端模块共享的 TypeScript 数据契约。 */
export type MessageRole = 'user' | 'assistant'

export type MessageStatus = 'done' | 'streaming' | 'error' | 'stopped'

export interface ChatMessage {
  id: string
  role: MessageRole
  content: string
  createdAt: string
  status?: MessageStatus
}

export interface ConversationPreview {
  id: string
  title: string
  summary: string
  active?: boolean
  pinned?: boolean
}
