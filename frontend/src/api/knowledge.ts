/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import type { KnowledgeDocument, KnowledgeGraphData } from '../types/knowledge'
import { authorizedFetch, readApiData } from './http'

export async function uploadKnowledgeDocument(file: File) {
  const formData = new FormData()
  formData.append('file', file)

  const response = await authorizedFetch('/api/knowledge/documents', {
    method: 'POST',
    body: formData,
  })
  return readApiData<KnowledgeDocument>(response)
}

export async function listKnowledgeDocuments() {
  const response = await authorizedFetch('/api/knowledge/documents')
  return readApiData<KnowledgeDocument[]>(response)
}

export async function deleteKnowledgeDocument(documentId: string) {
  const response = await authorizedFetch(`/api/knowledge/documents/${documentId}`, {
    method: 'DELETE',
  })
  return readApiData<null>(response)
}

export async function cancelKnowledgeDocument(documentId: string) {
  const response = await authorizedFetch(`/api/knowledge/documents/${documentId}/cancel`, {
    method: 'POST',
  })
  return readApiData<KnowledgeDocument>(response)
}

export async function reparseKnowledgeDocument(documentId: string) {
  const response = await authorizedFetch(`/api/knowledge/documents/${documentId}/reparse`, { method: 'POST' })
  return readApiData<KnowledgeDocument>(response)
}

export async function getKnowledgeGraph(documentId?: string) {
  const query = documentId ? `?documentId=${encodeURIComponent(documentId)}` : ''
  const response = await authorizedFetch(`/api/knowledge/documents/graph${query}`)
  return readApiData<KnowledgeGraphData>(response)
}

export async function deleteKnowledgeGraphNode(nodeId: string, nodeType: string) {
  const query = new URLSearchParams({ nodeId, nodeType })
  const response = await authorizedFetch(`/api/knowledge/documents/graph/nodes?${query}`, {
    method: 'DELETE',
  })
  return readApiData<null>(response)
}
