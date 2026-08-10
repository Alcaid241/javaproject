/** 文件职责：定义前端模块共享的 TypeScript 数据契约。 */
export interface CurrentUser {
  id: number
  username: string
  nickname: string
  role: string
}

export interface LoginResult {
  accessToken: string
  tokenType: string
  expiresIn: number
  user: CurrentUser
}
