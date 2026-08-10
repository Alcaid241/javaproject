# AI 聊天助手前端交互设计规划

## 1. 项目现状分析

当前项目是一个基于 Java 的 AI 聊天助手后端，主要技术栈如下：

- Java 17
- Spring Boot 3.2.6
- LangChain4j 1.0.0-beta3
- WebFlux `Flux<String>` 流式响应
- MongoDB 聊天记忆存储
- MySQL + MyBatis-Plus 业务数据存储
- DashScope / OpenAI 模型接入
- RAG 检索与工具调用能力

核心启动类：

- `src/main/java/com/javaai/langchain4j/Xiaozhiapp.java`

核心聊天接口：

- `src/main/java/com/javaai/langchain4j/Controller/XiaozhiController.java`

接口信息：

```http
POST /Xiaozhi/chat
Content-Type: application/json
Accept: text/stream
```

请求体：

```json
{
  "memoryId": 10001,
  "message": "你好，请介绍一下你自己"
}
```

响应类型：

```java
Flux<String>
```

这说明后端已经具备流式输出能力，前端需要重点支持“边生成边展示”的聊天体验。

聊天请求参数定义在：

- `src/main/java/com/javaai/langchain4j/bean/ChatForm.java`

字段：

```java
private Long memoryId;
private String message;
```

AI Agent 定义在：

- `src/main/java/com/javaai/langchain4j/assistant/XiaozhiAgent.java`

该 Agent 已接入：

- 流式大模型 `qwenStreamingChatModel`
- 会话记忆 `chatMemoryProviderXiaozhi`
- 工具调用 `appointmentTools`
- RAG 检索 `contentRetrieverXiaozhiPincone`

此外，项目中还有 MCP 工具接口：

- `src/main/java/com/javaai/langchain4j/Controller/McpDemoController.java`

可作为后续前端扩展功能，例如工具面板、知识查询面板、调试面板等。

## 2. 前端目标

为该 AI 聊天助手设计并实现一个美观、简洁、易用的聊天交互前端。

核心目标：

- 提供类似 ChatGPT / 通义千问的现代聊天体验
- 支持后端流式响应，AI 回复实时展示
- 支持多会话和上下文记忆
- 支持 Markdown、代码块、复制回复等常用 AI 聊天能力
- 页面风格简洁清爽，适合学习项目、演示项目和后续扩展
- 与现有 Spring Boot 后端低耦合，方便独立开发和部署

## 3. 推荐技术选型

### 3.1 前端框架

推荐使用：

```text
Vue 3 + Vite + TypeScript
```

选择理由：

- 项目轻量，启动快，适合当前 Java 后端项目增加前端子工程
- Vue 3 组件化清晰，适合快速实现聊天界面
- TypeScript 可以让消息结构、接口请求、会话状态更安全
- Vite 开发体验好，适合前后端分离联调

如果后续更偏向 React，也可以替换为：

```text
React + Vite + TypeScript
```

但当前规划推荐 Vue 3。

### 3.2 样式方案

推荐使用：

```text
Tailwind CSS
```

选择理由：

- 快速构建现代 UI
- 适合聊天气泡、侧边栏、按钮、输入框等样式组合
- 不需要引入大型 UI 组件库，页面更轻量
- 更容易做响应式和深色模式

### 3.3 图标库

推荐使用：

```text
lucide-vue-next
```

用于：

- 发送按钮
- 新建会话
- 删除会话
- 复制回复
- 停止生成
- 设置入口
- 菜单折叠

### 3.4 Markdown 与代码高亮

推荐使用：

```text
markdown-it
highlight.js
```

用于渲染 AI 回复中的：

- 标题
- 列表
- 表格
- 代码块
- 引用
- 链接

### 3.5 网络请求

推荐使用浏览器原生：

```text
fetch + ReadableStream + TextDecoder
```

原因：

- 当前后端接口是 `POST /Xiaozhi/chat`
- 响应是 `text/stream;charset=utf-8`
- 不适合直接使用 `EventSource`，因为 `EventSource` 更适合 `GET text/event-stream`
- `fetch` 可以很好地处理 POST 流式响应

## 4. 页面整体设计

推荐采用左右布局：

```text
┌─────────────────────────────────────────────────────────┐
│                    顶部/主容器                          │
├───────────────┬─────────────────────────────────────────┤
│               │                                         │
│   会话侧边栏   │              聊天主区域                 │
│               │                                         │
│ - 新建会话     │  - 顶部标题                             │
│ - 会话列表     │  - 消息列表                             │
│ - 设置入口     │  - 输入框                               │
│               │                                         │
└───────────────┴─────────────────────────────────────────┘
```

### 4.1 左侧会话栏

功能：

- 新建会话
- 显示会话列表
- 切换会话
- 删除会话
- 自动显示会话标题
- 移动端可折叠

初版会话数据可以保存在 `localStorage`，不依赖后端新增接口。

### 4.2 聊天主区域

组成：

- 顶部标题区
- 消息展示区
- 底部输入区

顶部标题区显示：

- 当前助手名称，例如“硅谷小智”
- 当前会话状态
- 清空会话按钮
- 设置按钮

消息展示区：

- 用户消息靠右
- AI 消息靠左
- AI 回复支持流式追加
- 自动滚动到底部
- 支持复制 AI 回复

底部输入区：

- 多行输入框
- `Enter` 发送
- `Shift + Enter` 换行
- 发送中显示停止按钮
- 空内容禁止发送

## 5. 核心功能规划

### 5.1 流式聊天

前端调用：

```http
POST http://localhost:8080/Xiaozhi/chat
```

请求体：

```json
{
  "memoryId": 10001,
  "message": "帮我预约明天上午的门诊"
}
```

前端处理流程：

1. 用户输入消息
2. 将用户消息立即加入消息列表
3. 创建一条空的 AI 消息
4. 发起 `fetch` 请求
5. 通过 `response.body.getReader()` 读取流
6. 每读取到一个 chunk，就追加到 AI 消息内容中
7. 流结束后，将 AI 消息标记为完成
8. 如果中断或报错，展示错误状态

伪代码：

```ts
const response = await fetch('/Xiaozhi/chat', {
  method: 'POST',
  headers: {
    'Content-Type': 'application/json'
  },
  body: JSON.stringify({ memoryId, message }),
  signal: abortController.signal
})

const reader = response.body?.getReader()
const decoder = new TextDecoder('utf-8')

while (true) {
  const { done, value } = await reader.read()
  if (done) break

  const chunk = decoder.decode(value, { stream: true })
  appendAssistantMessage(chunk)
}
```

### 5.2 会话记忆

后端通过 `memoryId` 区分聊天记忆，因此前端需要为每个会话维护一个唯一 `memoryId`。

推荐策略：

```ts
const memoryId = Date.now()
```

每个会话结构：

```ts
interface Conversation {
  id: string
  memoryId: number
  title: string
  messages: ChatMessage[]
  createdAt: number
  updatedAt: number
}
```

消息结构：

```ts
interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  createdAt: number
  status?: 'streaming' | 'done' | 'error'
}
```

本地存储：

```text
localStorage key: xiaozhi-chat-conversations
```

### 5.3 Markdown 渲染

AI 回复内容可能包含：

- 分点说明
- 表格
- 代码块
- 链接
- 引用

因此 AI 消息需要通过 Markdown 渲染器展示。

用户消息可以直接纯文本展示，避免用户输入被当作 HTML 解析。

### 5.4 停止生成

通过 `AbortController` 实现。

交互逻辑：

- 发送中，发送按钮变为“停止”按钮
- 点击停止后中断请求
- 已生成内容保留
- AI 消息状态从 `streaming` 改为 `done` 或 `stopped`

### 5.5 复制回复

每条 AI 消息右上角显示复制按钮。

点击后：

- 将纯 Markdown 文本复制到剪贴板
- 显示“已复制”提示

### 5.6 重新生成

针对最后一轮对话：

- 删除最后一条 AI 回复
- 使用上一条用户消息重新请求接口
- 使用同一个 `memoryId`

初版可选做，建议第二阶段实现。

### 5.7 错误处理

需要处理以下情况：

- 后端服务未启动
- 网络异常
- 流式响应中断
- 返回内容为空
- 用户输入为空
- 用户连续点击发送

展示方式：

- 消息气泡中显示错误提示
- 输入区上方显示轻量提示
- 不使用浏览器原生 alert

## 6. 推荐项目目录结构

建议在当前项目根目录新增前端子项目：

```text
frontend/
  package.json
  vite.config.ts
  tsconfig.json
  index.html
  src/
    main.ts
    App.vue
    styles/
      index.css
    api/
      chat.ts
      mcp.ts
    types/
      chat.ts
    stores/
      chatStore.ts
    utils/
      id.ts
      storage.ts
    components/
      layout/
        AppShell.vue
      sidebar/
        ConversationSidebar.vue
      chat/
        ChatHeader.vue
        MessageList.vue
        MessageBubble.vue
        ChatComposer.vue
        MarkdownRenderer.vue
        EmptyState.vue
      common/
        IconButton.vue
        Toast.vue
```

## 7. 组件职责设计

### 7.1 `AppShell.vue`

职责：

- 页面整体布局
- 管理侧边栏展开/收起
- 组合会话栏和聊天区域

### 7.2 `ConversationSidebar.vue`

职责：

- 展示会话列表
- 新建会话
- 切换会话
- 删除会话
- 移动端适配

### 7.3 `ChatHeader.vue`

职责：

- 展示助手名称
- 展示当前会话标题
- 提供清空会话、设置等操作入口

### 7.4 `MessageList.vue`

职责：

- 渲染消息列表
- 监听消息变化自动滚动到底部
- 展示空状态

### 7.5 `MessageBubble.vue`

职责：

- 区分用户消息和 AI 消息样式
- AI 消息使用 Markdown 渲染
- 提供复制按钮
- 展示生成中状态

### 7.6 `ChatComposer.vue`

职责：

- 输入框
- 发送按钮
- 停止按钮
- 快捷键处理
- 输入状态控制

### 7.7 `MarkdownRenderer.vue`

职责：

- Markdown 转 HTML
- 代码高亮
- 链接安全处理
- 样式统一

## 8. UI 风格建议

整体风格：

- 简洁
- 轻量
- 现代
- 低干扰
- 类 ChatGPT，但有自己的项目辨识度

推荐视觉设计：

- 背景：浅灰或轻微渐变
- 主聊天区：白色卡片或透明容器
- 用户气泡：蓝色或主题色
- AI 气泡：白色 / 浅灰，带轻微阴影
- 输入框：圆角大输入框，底部固定
- 字体：系统默认字体，中文显示自然
- 最大内容宽度：`900px - 1000px`
- 移动端：侧边栏抽屉化，聊天区全宽

颜色建议：

```text
主色：#2563eb
背景：#f8fafc
边框：#e5e7eb
用户气泡：#2563eb
AI 气泡：#ffffff
正文：#111827
次级文字：#6b7280
```

## 9. 后端配套建议

### 9.1 跨域配置

如果前端运行在：

```text
http://localhost:5173
```

后端运行在：

```text
http://localhost:8080
```

需要处理跨域。

推荐新增 Spring CORS 配置，允许开发环境访问：

```java
@Configuration
public class CorsConfig implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("http://localhost:5173")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(false);
    }
}
```

也可以在 Vite 中配置代理，将 `/api` 转发到后端，避免浏览器跨域问题。

推荐开发阶段使用 Vite 代理：

```ts
server: {
  proxy: {
    '/api': {
      target: 'http://localhost:8080',
      changeOrigin: true,
      rewrite: path => path.replace(/^\/api/, '')
    }
  }
}
```

前端实际请求：

```text
/api/Xiaozhi/chat
```

代理后转发到：

```text
http://localhost:8080/Xiaozhi/chat
```

### 9.2 配置安全建议

当前 `application.properties` 中包含模型 API Key、数据库账号密码等敏感配置。

建议后续改为：

```properties
langchain4j.community.dashscope.chat-model.api-key=${DASHSCOPE_API_KEY}
spring.datasource.password=${MYSQL_PASSWORD}
```

本地通过环境变量或私有配置文件注入，避免泄露。

### 9.3 接口命名建议

当前接口路径为：

```text
/Xiaozhi/chat
```

建议后续统一为小写 REST 风格：

```text
/api/xiaozhi/chat
```

但为了不影响现有后端，前端初版仍直接对接现有接口。

## 10. 可选扩展功能

### 10.1 MCP 工具面板

项目中已有 MCP 工具接口：

```text
GET /mcp/tools?toolName=xxx&query=xxx
POST /mcp/tools/{toolName}
```

后续前端可以增加一个“工具”面板：

- 展示可用工具
- 手动输入参数调用工具
- 展示工具返回结果
- 用于调试 MCP 能力

### 10.2 设置面板

可配置：

- 后端接口地址
- 主题模式
- 是否自动生成会话标题
- 是否展示调试信息
- 默认 memoryId 策略

### 10.3 会话导出

支持导出为：

- Markdown
- JSON
- TXT

### 10.4 语音输入

可以接入浏览器 Web Speech API，作为增强功能。

### 10.5 文件上传

如果后端后续支持 RAG 文档上传，前端可以增加上传入口。

## 11. 分阶段执行计划

前端建设建议拆分为 6 个阶段推进。每个阶段都应该有明确目标、开发内容、产出物和验收标准，避免一次性实现过多功能导致联调困难。

### 阶段一：项目初始化与基础工程搭建

#### 阶段目标

搭建一个可运行、可维护、可扩展的前端工程骨架。

#### 主要任务

1. 在项目根目录创建 `frontend` 子项目
2. 初始化 `Vue 3 + Vite + TypeScript`
3. 配置 Tailwind CSS
4. 配置基础目录结构
5. 配置 Vite 开发代理
6. 配置基础全局样式
7. 创建基础页面入口

#### 涉及文件

```text
frontend/
  package.json
  vite.config.ts
  tsconfig.json
  index.html
  src/
    main.ts
    App.vue
    styles/index.css
```

#### 技术重点

- 使用 Vite 作为开发和构建工具
- 使用 TypeScript 约束消息、会话、接口类型
- 使用 Tailwind CSS 快速实现 UI 样式
- 使用 Vite proxy 代理后端接口，避免开发阶段跨域问题

#### 验收标准

- 执行 `npm install` 成功
- 执行 `npm run dev` 后可以打开前端页面
- 页面能显示基础布局
- `/api` 请求能够被代理到 `http://localhost:8080`

---

### 阶段二：静态聊天界面搭建

#### 阶段目标

先不接入真实后端，完成聊天页面的静态 UI 和基础交互布局。

#### 主要任务

1. 实现整体布局 `AppShell.vue`
2. 实现左侧会话栏 `ConversationSidebar.vue`
3. 实现聊天顶部栏 `ChatHeader.vue`
4. 实现消息列表 `MessageList.vue`
5. 实现消息气泡 `MessageBubble.vue`
6. 实现输入区 `ChatComposer.vue`
7. 实现空状态页面 `EmptyState.vue`
8. 增加桌面端和移动端响应式布局

#### 涉及文件

```text
frontend/src/components/layout/AppShell.vue
frontend/src/components/sidebar/ConversationSidebar.vue
frontend/src/components/chat/ChatHeader.vue
frontend/src/components/chat/MessageList.vue
frontend/src/components/chat/MessageBubble.vue
frontend/src/components/chat/ChatComposer.vue
frontend/src/components/chat/EmptyState.vue
```

#### 技术重点

- 用户消息和 AI 消息视觉区分
- 输入框固定在底部
- 聊天内容区域自动撑满页面
- 移动端侧边栏可折叠
- 页面整体风格简洁、美观、低干扰

#### 验收标准

- 页面结构完整，包括侧边栏、聊天区、输入框
- 静态模拟消息展示正常
- 用户消息靠右，AI 消息靠左
- 移动端布局不溢出
- 输入框支持多行输入

---

### 阶段三：接入后端流式聊天接口

#### 阶段目标

完成和后端 `/Xiaozhi/chat` 的真实联调，实现 AI 回复流式输出。

#### 主要任务

1. 定义聊天相关 TypeScript 类型
2. 封装 `chat.ts` API 请求方法
3. 使用 `fetch` 调用 `POST /api/Xiaozhi/chat`
4. 使用 `ReadableStream` 读取流式响应
5. 使用 `TextDecoder` 解码文本 chunk
6. 实现 AI 消息实时追加显示
7. 实现发送中状态
8. 实现停止生成
9. 实现基础错误处理

#### 涉及文件

```text
frontend/src/types/chat.ts
frontend/src/api/chat.ts
frontend/src/stores/chatStore.ts
frontend/src/components/chat/ChatComposer.vue
frontend/src/components/chat/MessageList.vue
frontend/src/components/chat/MessageBubble.vue
```

#### 接口对接

前端请求：

```text
POST /api/Xiaozhi/chat
```

Vite 代理转发到：

```text
POST http://localhost:8080/Xiaozhi/chat
```

请求体：

```json
{
  "memoryId": 10001,
  "message": "你好"
}
```

#### 技术重点

- 当前接口是 `POST` 流式接口，优先使用 `fetch`，不使用 `EventSource`
- 使用 `AbortController` 实现停止生成
- AI 消息在流式读取过程中不断更新，而不是等完整响应结束后再展示
- 请求失败时要保留用户消息，并给出明确错误提示

#### 验收标准

- 输入消息后可以成功调用后端接口
- AI 回复可以实时流式展示
- 点击停止可以中断当前生成
- 后端未启动时有友好错误提示
- 发送过程中不能重复提交同一条消息

---

### 阶段四：会话管理与本地持久化

#### 阶段目标

实现多会话管理，并通过 `memoryId` 对接后端聊天记忆。

#### 主要任务

1. 前端为每个会话生成唯一 `memoryId`
2. 实现新建会话
3. 实现会话切换
4. 实现会话删除
5. 实现清空当前会话
6. 根据第一条用户消息生成会话标题
7. 使用 `localStorage` 持久化会话列表和消息记录
8. 页面刷新后恢复历史会话

#### 涉及文件

```text
frontend/src/stores/chatStore.ts
frontend/src/utils/id.ts
frontend/src/utils/storage.ts
frontend/src/components/sidebar/ConversationSidebar.vue
frontend/src/components/chat/ChatHeader.vue
```

#### 数据结构

```ts
interface Conversation {
  id: string
  memoryId: number
  title: string
  messages: ChatMessage[]
  createdAt: number
  updatedAt: number
}
```

```ts
interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  createdAt: number
  status?: 'streaming' | 'done' | 'error' | 'stopped'
}
```

#### 技术重点

- 每个会话必须对应独立 `memoryId`
- 切换会话后，请求必须携带当前会话的 `memoryId`
- 本地消息记录只作为前端展示，真正上下文仍由后端根据 `memoryId` 管理
- 删除会话只删除前端本地记录，不影响后端 MongoDB 中已有记忆，除非后续增加后端删除接口

#### 验收标准

- 可以新建多个会话
- 不同会话之间消息互不混淆
- 切换会话后继续对话能保持对应上下文
- 刷新页面后会话记录仍存在
- 可以删除和清空会话

---

### 阶段五：消息展示体验增强

#### 阶段目标

提升 AI 聊天体验，使回复内容更易读、更像成熟 AI 助手产品。

#### 主要任务

1. 接入 Markdown 渲染
2. 接入代码高亮
3. 实现 AI 回复复制
4. 实现自动滚动到底部
5. 实现重新生成最后一条回复
6. 优化长文本、代码块、表格显示
7. 增加 loading 和生成中动效
8. 增加轻量 Toast 提示

#### 涉及文件

```text
frontend/src/components/chat/MarkdownRenderer.vue
frontend/src/components/chat/MessageBubble.vue
frontend/src/components/chat/MessageList.vue
frontend/src/components/common/Toast.vue
frontend/src/stores/chatStore.ts
```

#### 技术重点

- AI 消息使用 Markdown 渲染，用户消息保持纯文本
- 代码块需要支持横向滚动，避免撑破页面
- 复制内容复制原始 Markdown 文本，而不是 HTML
- 自动滚动需要避免用户手动查看历史消息时被强制拉到底部

#### 验收标准

- AI 回复中的 Markdown 能正常展示
- 代码块有高亮效果
- 点击复制可以复制 AI 回复内容
- 回复生成过程中页面能自然滚动
- 重新生成功能可以复用上一条用户问题

---

### 阶段六：联调、优化与扩展预留

#### 阶段目标

完成前后端整体联调，优化体验，并为后续 MCP 工具面板、设置面板等功能预留结构。

#### 主要任务

1. 完整联调 Spring Boot 后端和 Vite 前端
2. 测试 `/Xiaozhi/chat` 流式响应稳定性
3. 测试多轮上下文对话
4. 测试停止生成、异常重试、网络错误
5. 优化移动端体验
6. 整理构建和部署方式
7. 预留 MCP 工具调用 API 封装
8. 预留设置面板入口
9. 检查敏感配置是否需要迁移到环境变量

#### 涉及文件

```text
frontend/src/api/mcp.ts
frontend/src/components/settings/SettingsDrawer.vue
frontend/vite.config.ts
src/main/resources/application.properties
```

#### 技术重点

- 开发环境使用 Vite proxy
- 生产环境可以选择前后端分离部署，也可以将前端构建产物交给 Spring Boot 或 Nginx 托管
- MCP 工具面板可以作为第二期功能，不阻塞聊天主流程
- 敏感配置应逐步从 `application.properties` 迁移到环境变量

#### 验收标准

- 前端和后端可以稳定联调
- 普通对话、多轮对话、流式中断都可用
- 页面在桌面端和移动端显示正常
- `npm run build` 可以成功构建
- 项目文档能指导后续继续开发

## 12. 阶段优先级建议

### 必须优先完成

- 阶段一：项目初始化与基础工程搭建
- 阶段二：静态聊天界面搭建
- 阶段三：接入后端流式聊天接口

这三个阶段完成后，项目就已经具备基本可用的 AI 聊天前端。

### 建议随后完成

- 阶段四：会话管理与本地持久化
- 阶段五：消息展示体验增强

这两个阶段决定产品体验是否接近真实 AI 聊天应用。

### 可作为后续扩展

- 阶段六中的 MCP 工具面板
- 设置面板
- 会话导出
- 文件上传
- 语音输入

这些功能不建议一开始就做，应该在主聊天链路稳定后再扩展。

## 12. 推荐最终效果

前端完成后，用户可以：

- 打开网页进入 AI 聊天页面
- 新建一个会话
- 输入问题并发送
- 看到 AI 实时流式回复
- 多轮对话保持上下文
- 切换不同会话，各自拥有独立记忆
- 复制 AI 回复内容
- 清空或删除会话
- 在桌面端和移动端都有良好体验

## 13. 总结

该项目后端已经具备 AI 聊天助手的核心能力，包括流式输出、上下文记忆、工具调用和 RAG 检索。前端设计的重点不是复杂功能堆叠，而是把这些能力以简洁、稳定、直观的方式呈现出来。

推荐先完成一个高质量的聊天主界面：

```text
Vue 3 + Vite + TypeScript + Tailwind CSS + fetch 流式读取
```

然后再逐步扩展 MCP 工具面板、设置面板、会话导出、文件上传等高级能力。
