/** 文件职责：提供 utils\format.ts 对应的前端基础能力。 */
export function formatCurrentTime() {
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date())
}
