/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import { authorizedFetch, readApiData } from './http'

export interface Conversation {
  id: number
  title: string
  pinned: boolean
  createdAt: string
  updatedAt: string
}

export interface ConversationMessage {
  role: 'user' | 'assistant'
  content: string
}

export async function listConversations() {
  const response = await authorizedFetch('/api/conversations')
  return readApiData<Conversation[]>(response)
}

export async function createConversation() {
  const response = await authorizedFetch('/api/conversations', { method: 'POST' })
  return readApiData<Conversation>(response)
}

export async function getConversationMessages(conversationId: number) {
  const response = await authorizedFetch(`/api/conversations/${conversationId}/messages`)
  return readApiData<ConversationMessage[]>(response)
}

export async function setConversationPinned(conversationId: number, pinned: boolean) {
  const response = await authorizedFetch(`/api/conversations/${conversationId}/pin?pinned=${pinned}`, { method: 'PUT' })
  return readApiData<Conversation>(response)
}

export async function deleteConversation(conversationId: number) {
  const response = await authorizedFetch(`/api/conversations/${conversationId}`, { method: 'DELETE' })
  return readApiData<null>(response)
}
