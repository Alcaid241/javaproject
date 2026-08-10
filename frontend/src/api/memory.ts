/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import { authorizedFetch, readApiData } from './http'

export interface ConversationSummary {
  conversationId: number
  userGoal: string
  banks: string[]
  years: number[]
  metrics: string[]
  confirmedData: string[]
  evidenceReferences: string[]
  completedSteps: string[]
  pendingSteps: string[]
  outputPreference: string
  estimatedTokens: number
}

export interface UserAnalysisPreference {
  userId: number
  preferredBanks: string[]
  preferredMetrics: string[]
  preferredOutputFormat: string
  analysisDepth: string
  personalizationEnabled: boolean
  updatedAt: string
}

export async function clearConversationContext(conversationId: number) {
  const response = await authorizedFetch(`/api/memory/contexts/${conversationId}`, { method: 'DELETE' })
  return readApiData<null>(response)
}

export async function getPreferences() {
  const response = await authorizedFetch('/api/memory/preferences')
  return readApiData<UserAnalysisPreference | null>(response)
}

export async function updatePreferences(value: Pick<UserAnalysisPreference,
  'preferredBanks' | 'preferredMetrics' | 'preferredOutputFormat' | 'analysisDepth'>) {
  const response = await authorizedFetch('/api/memory/preferences', {
    method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(value),
  })
  return readApiData<UserAnalysisPreference>(response)
}

export async function setPersonalization(enabled: boolean) {
  const response = await authorizedFetch(`/api/memory/preferences/personalization?enabled=${enabled}`, { method: 'PUT' })
  return readApiData<UserAnalysisPreference>(response)
}

export async function deletePreferences() {
  const response = await authorizedFetch('/api/memory/preferences', { method: 'DELETE' })
  return readApiData<null>(response)
}
