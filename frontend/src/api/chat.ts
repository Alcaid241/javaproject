/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
export interface StreamChatParams {
  memoryId: number
  message: string
  signal?: AbortSignal
  onChunk: (chunk: string) => void
  idleTimeoutMs?: number
}

export async function streamChat({ memoryId, message, signal, onChunk, idleTimeoutMs = 60000 }: StreamChatParams) {
  const doneMarker = '__XIAOZHI_DONE__'
  const requestController = new AbortController()
  let timeoutId: ReturnType<typeof setTimeout> | undefined
  let timedOut = false

  const abortFromCaller = () => requestController.abort(signal?.reason)
  signal?.addEventListener('abort', abortFromCaller, { once: true })

  const resetTimeout = () => {
    if (timeoutId) {
      clearTimeout(timeoutId)
    }

    timeoutId = setTimeout(() => {
      timedOut = true
      requestController.abort()
    }, idleTimeoutMs)
  }

  try {
    resetTimeout()

    const response = await authorizedFetch('/api/Xiaozhi/chat', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({ memoryId, message }),
      signal: requestController.signal,
    })

    if (!response.ok) {
      throw new Error(`聊天接口请求失败：${response.status} ${response.statusText}`)
    }

    if (!response.body) {
      throw new Error('当前浏览器不支持流式响应读取')
    }

    const reader = response.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let pendingText = ''

    try {
      while (true) {
        const { done, value } = await reader.read()

        if (done) {
          break
        }

        resetTimeout()

        pendingText += decoder.decode(value, { stream: true })
        const markerIndex = pendingText.indexOf(doneMarker)

        if (markerIndex >= 0) {
          const finalText = pendingText.slice(0, markerIndex).replace(/\n$/, '')

          if (finalText) {
            onChunk(finalText)
          }

          await reader.cancel('response completed')
          return
        }

        const safeLength = Math.max(0, pendingText.length - doneMarker.length + 1)

        if (safeLength > 0) {
          onChunk(pendingText.slice(0, safeLength))
          pendingText = pendingText.slice(safeLength)
        }
      }

      pendingText += decoder.decode()

      if (pendingText) {
        onChunk(pendingText)
      }
    } finally {
      reader.releaseLock()
    }
  } catch (error) {
    if (timedOut) {
      throw new Error(`后端超过 ${Math.round(idleTimeoutMs / 1000)} 秒没有继续输出，请稍后重试`)
    }

    throw error
  } finally {
    if (timeoutId) {
      clearTimeout(timeoutId)
    }

    signal?.removeEventListener('abort', abortFromCaller)
  }
}
import { authorizedFetch } from './http'
