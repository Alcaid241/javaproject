/** 文件职责：定义前端模块共享的 TypeScript 数据契约。 */
export type DocumentParseStatus =
  | 'queued'
  | 'parsing'
  | 'extracting'
  | 'writing_graph'
  | 'completed'
  | 'failed'
  | 'cancelling'
  | 'cancelled'
  | 'deleting'

export interface KnowledgeDocument {
  id: string
  name: string
  size: number
  type: string
  status: DocumentParseStatus
  progress: number
  uploadedAt: string
  entities?: number
  relations?: number
  chunks?: number
  processedChunks?: number
  currentChunk?: number
  error?: string
}

export interface KnowledgeGraphNode {
  id: string
  label: string
  type: string
  description: string
  documentName: string
  properties: Record<string, string | number | boolean>
}

export interface KnowledgeGraphEdge {
  id: string
  source: string
  target: string
  type: string
  evidence: string
  documentName: string
}

export interface KnowledgeGraphData {
  nodes: KnowledgeGraphNode[]
  edges: KnowledgeGraphEdge[]
  documentCount: number
  entityCount: number
  relationCount: number
}
