# 星图：银行年报知识图谱与智能分析系统

星图是一个面向中国银行年报的知识增强型 Agent 系统。项目将文档解析、指标标准化、Neo4j 知识图谱、Pinecone 向量检索、多步骤任务编排和证据约束回答组合在一起，并提供 Vue 3 管理界面、异步任务事件流和完整的 Agent 运行审计。

本 README 描述当前仓库中的实际实现。

## 核心能力

- 用户注册、登录和 JWT 无状态认证。
- 银行年报 PDF 上传、异步解析和 OCR。
- 银行年报目标章节路由、指标抽取、标准化及来源追踪。
- Neo4j 图谱写入、查询、可视化和节点管理。
- Pinecone 向量写入、召回及 namespace 迁移。
- 银行、年份、指标三元组的精确查询。
- 指标比较、趋势分析、增长率计算和证据校验。
- 图谱未命中时的向量 Top-K 补全流程。
- 候选一致时自动补图，候选冲突时由用户确认。
- Planning、Skill Registry、ReAct、重试、熔断和执行预算。
- MySQL 任务审计、SSE 事件、执行轨迹、Prompt 发布和反思报告。
- Redis 会话上下文、用户偏好和待确认候选。
- MongoDB LangChain4j 聊天记忆。
- 独立 Python MCP 年报解析服务及 OCR 支持。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.2、LangChain4j、MyBatis-Plus、WebFlux |
| 前端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Tailwind CSS |
| 大模型 | DashScope `qwen-plus`，同时保留 OpenAI 兼容接入能力 |
| Embedding | DashScope `text-embedding-v3` |
| 主数据与审计 | MySQL 8 |
| 会话状态 | Redis、MongoDB |
| 知识图谱 | Neo4j 5 |
| 向量库 | Pinecone |
| 文档解析 | Python MCP、Poppler、Tesseract |
| 韧性与观测 | Resilience4j、任务事件、技能审计、检索日志 |

## 总体架构

```mermaid
flowchart TB
    U["用户"] --> FE["Vue 3 / TypeScript 前端"]
    FE -->|"JWT + REST"| API["Spring Boot API"]
    API -->|"SSE任务事件"| FE

    subgraph ACCESS["接入与路由层"]
        API --> AUTH["认证、用户、会话权限"]
        API --> TASK["AgentTaskService"]
        API --> DOCAPI["文档与图谱管理API"]
        TASK --> CONFIRM{"候选确认指令？"}
        CONFIRM -->|是| CONFIRM_FLOW["确认写入 / 拒绝写入"]
        CONFIRM -->|否| HARD{"纯指标A+B硬路由？"}
        HARD -->|是| DIRECT_METRIC["ProfessionalMetricQuerySkill"]
        HARD -->|否| FUNNEL["Perception Funnel<br/>安全 / 普通问答 / 专业领域"]
        FUNNEL -->|普通问答| CHAT["GeneralChatAssistant直答"]
        FUNNEL -->|专业任务| NORMALIZE["指标字典与归一化"]
    end

    subgraph AGENT["专业Agent执行层"]
        NORMALIZE --> PLAN["PlanningService<br/>LLM规划 + 确定性降级"]
        PLAN --> ORCH["AgentOrchestrator / ReAct"]
        ORCH --> REG["Skill Registry"]
        REG --> METRIC["精确指标查询<br/>knowledge.metric.lookup"]
        REG --> GRAPH["通用图谱查询<br/>knowledge.graph.query"]
        REG --> SEMANTIC["语义检索"]
        REG --> DOMAIN["校验 / 计算 / 比较 / 风险汇总"]
        REG --> ANSWER["证据约束回答"]
        DIRECT_METRIC --> METRIC_ENGINE["精确指标查询引擎"]
        METRIC --> METRIC_ENGINE
    end

    subgraph KNOWLEDGE["知识查询与补全层"]
        METRIC_ENGINE --> METRIC_TOOL["Neo4j指标工具"]
        METRIC_TOOL -->|未命中| TOPK["Pinecone Top-K"]
        TOPK --> EXTRACT["候选抽取"]
        EXTRACT --> RECONCILE["单位标准化、归并、歧义判断"]
        RECONCILE -->|一致| AUTOWRITE["自动补图"]
        RECONCILE -->|冲突| PENDING["Redis待确认候选"]
        GRAPH --> GRAPH_SERVICE["Neo4j年报指标证据"]
        SEMANTIC --> VECTOR_SEARCH["Pinecone语义证据"]
    end

    subgraph INGEST["文档摄取层"]
        DOCAPI --> UPLOAD["上传、任务、取消、重解析、删除"]
        UPLOAD --> MCP["Python年报解析MCP<br/>书签/目录路由 · Poppler · Tesseract OCR"]
        MCP --> EXTRACT_GRAPH["指标候选校验与标准化"]
        EXTRACT_GRAPH --> WRITE_GRAPH["写入银行指标Neo4j图谱"]
        EXTRACT_GRAPH --> EMBED["指标证据Embedding写入Pinecone"]
    end

    subgraph MEMORY["记忆与上下文治理层"]
        TASK --> CTX["ConversationContextService"]
        CTX --> WORKING["Redis WorkingContext<br/>任务摘要、历史摘要、固定事实"]
        CTX --> HISTORY["MongoDB完整聊天历史与按需恢复"]
        CHAT --> HISTORY
        ANSWER --> HISTORY
        TASK --> PREF["用户显式偏好"]
        TASK --> PROFILE["异步用户画像候选"]
        TASK --> COMPRESS["异步上下文压缩"]
        COMPRESS --> BUDGET["Token预算与压缩阈值"]
        COMPRESS --> LOCK["Redis会话锁"]
        COMPRESS --> SUMMARY_LLM["摘要模型"]
        COMPRESS --> WORKING
    end

    subgraph OBS["状态、观测与治理层"]
        TASK --> EVENT["任务事件与SSE"]
        ORCH --> AUDIT["执行、Skill、检索和答案审计"]
        PLAN --> PROMPT["Prompt Registry / 发布版本"]
        ORCH --> RESILIENCE["超时、重试、熔断、预算、取消"]
        ORCH --> REFLECTION["Skill候选与反思报告"]
    end

    AUTH --> MYSQL[("MySQL")]
    AUDIT --> MYSQL
    EVENT --> MYSQL
    PROMPT --> MYSQL
    PROFILE --> MYSQL
    PREF --> MYSQL
    METRIC_TOOL --> NEO[("Neo4j")]
    GRAPH_SERVICE --> NEO
    WRITE_GRAPH --> NEO
    TOPK --> PINE[("Pinecone")]
    VECTOR_SEARCH --> PINE
    EMBED --> PINE
    WORKING --> REDIS[("Redis")]
    PENDING --> REDIS
    LOCK --> REDIS
    HISTORY --> MONGO[("MongoDB")]
    PLAN --> LLM["DashScope / OpenAI兼容模型"]
    ANSWER --> LLM
    CHAT --> LLM
    EXTRACT --> LLM
```

## 请求处理链路

### 1. 候选确认指令

用户回复“确认加入第1项”“确认加入全部”“不写入”“不加入”等指令时，系统优先处理 Redis 中暂存的指标候选，不进入常规感知和规划流程。

### 2. 专业指标硬路由

当输入同时包含明确查询动作和指标字典中的具体指标时，`AgentTaskService` 会优先调用 `ProfessionalMetricQuerySkill`。

例如：

```text
查平安银行24年净利润
查看招商银行2023年不良贷款率
找工商银行2022年净息差
```

硬路由使用确定性规则完成：

1. 从问题中提取银行。
2. 将两位年份转换为四位年份。
3. 将指标名称或别名映射为标准指标代码。
4. 调用 `KnowledgeGraphMetricLookupTool` 精确查询 Neo4j。
5. 图谱命中后模板化返回，不调用 LLM。
6. 图谱未命中后才进入向量 Top-K 补全流程。

硬路由所需的银行、年份或指标不完整时，请求会回到感知链路。

> 纯指标查询的目标是低延迟和数值稳定。分析、比较、趋势、原因解释等任务应由感知与编排链路综合处理。

### 3. 感知、规划与 ReAct

未被硬路由直接处理的请求进入 `PerceptionFunnel`。感知结果包含安全状态、领域、意图、银行、年份、指标词和输出格式。

专业任务随后经过：

```text
指标归一化
→ PlanningService
→ ExecutionPlan校验
→ AgentOrchestrator
→ Skill执行/ReAct
→ 证据约束回答
```

规划遵循以下约束：

- 每一步只有一个独立目标和一个 Skill。
- 依赖只能指向已经出现的前置步骤。
- 最多12个原子步骤。
- 计划必须以唯一的 `ANSWER_GENERATE` 步骤结束。
- LLM规划失败时使用确定性降级计划。
- 精确的银行、年份、指标输入会选择 `knowledge.metric.lookup`。
- 开放式图谱问题继续使用 `knowledge.graph.query`。

普通问答在感知漏斗识别为 `GENERAL_CHAT` 后直接调用 `GeneralChatAssistant`，不进入指标归一化、Planning、Orchestrator或ReAct。系统仍创建轻量任务记录并发布SSE事件，用于保持前端交互和审计协议一致。

## 两类图谱查询能力

### 专业指标查询：`knowledge.metric.lookup`

适用于银行、年份和指标均明确的精确查询。

- 使用指标字典和标准指标代码。
- 调用确定性的 Neo4j 指标工具。
- 图谱命中后直接返回。
- 图谱未命中后执行向量候选抽取、归并和补图。
- 可被硬路由直接调用，也可被规划生成的精确指标步骤调用。

### 通用图谱查询：`knowledge.graph.query`

适用于风险、战略、组织、人才、AI举措和其他开放式图谱证据查询。

- 优先查询 Neo4j 图谱证据。
- 图谱无结果或不可用时使用向量降级。
- 返回结构化 `KnowledgeEvidence` 供后续校验、分析和回答步骤使用。
- 记录检索来源、耗时、结果数量和熔断状态。

两个 Skill 不互相替代：前者解决精确指标问题，后者解决开放式知识检索问题。

## 图谱未命中与指标补全

```mermaid
flowchart TD
    Q["精确指标查询"] --> G{"Neo4j命中？"}
    G -->|是| R["返回图谱事实与来源"]
    G -->|否| V["Pinecone Top-K召回"]
    V --> E["LLM抽取银行、年份、指标、数值、单位和证据"]
    E --> F["目标过滤、单位标准化、同指标归并"]
    F --> C{"候选一致？"}
    C -->|是| W["选择最高置信度证据并自动写入Neo4j"]
    W --> A["回答用户并说明已补图"]
    C -->|否| P["保存并展示待确认候选"]
    P --> U{"用户指令"}
    U -->|确认| I["写入指定候选"]
    U -->|不写入| N["清除候选，不修改图谱"]
```

补全规则：

- Top-K 默认最多10条，最低向量分数为0.8。
- 候选必须匹配目标银行、年份和指标。
- 金额按元、千元、万元、百万元、亿元转换到统一基础量后比较。
- 同一指标所有可比较候选一致时，选择置信度最高的一条自动补图。
- 单条自身已标记为不确定的证据不能绕过人工确认。
- 冲突候选只用于澄清，不能作为已确认事实交给最终回答模型。
- 图谱写入时金额统一规范化；用户澄清界面保留原文披露单位。

## 文档解析与入图

```mermaid
flowchart TD
    A["上传银行年报PDF"] --> B["PDF类型、大小和路径校验"]
    B --> C["保存至 data/knowledge/{userId}"]
    C --> D["创建MySQL文档任务"]
    D --> E["Python MCP按书签/目录定位目标章节"]
    E --> F["指标证据抽取/OCR"]
    F --> H["Java指标字典绑定、单位和口径校验"]
    H --> I["写入Bank/ReportingPeriod/Metric/MetricValue图谱"]
    H --> J["生成指标证据Embedding并写入Pinecone"]
    I --> K["更新分块进度与任务状态"]
    J --> K
```

- 默认单文件上限为30 MB。
- 只处理通过书签或打印目录定位到的会计数据、财务指标及管理层讨论分析章节。
- 文档任务支持查询、取消、重新解析和删除。
- 删除会协调清理文档任务、Neo4j关系、向量和本地文件。
- Python MCP 服务既可独立部署，也可由Java应用按配置拉起。

支持的文档类型：银行年报 PDF。

## Agent能力与运行保障

主要内置 Skill：

| Skill ID | 用途 |
| --- | --- |
| `knowledge.metric.lookup` | 精确银行指标查询及缺失补全 |
| `knowledge.graph.query` | 通用Neo4j图谱证据查询 |
| `knowledge.semantic.search` | 语义检索 |
| `knowledge.document.locate` | 来源文档定位 |
| `finance.metric.validate` | 指标口径、单位和证据校验 |
| `finance.metric.calculate` | 确定性指标计算输入组织 |
| `finance.bank.compare` | 跨银行或跨年度比较 |
| `finance.risk.summarize` | 风险证据汇总 |
| `knowledge.document.summarize` | 文档主题与关键证据整理 |
| `response.generate` | 汇总已执行步骤供最终回答使用 |

`AgentOrchestrator` 提供：

- 步骤依赖执行。
- 超时和分类重试。
- Resilience4j熔断。
- ReAct Thought/Action/Observation事件。
- Tool调用数、Token估算和总时长预算。
- 任务取消和失败状态持久化。

## 多轮记忆与上下文压缩

系统不是把全部历史消息无限追加到每次 Prompt，而是采用“完整历史 + 有界工作上下文”的双层记忆结构：

| 组件 | 职责 |
| --- | --- |
| MongoDB聊天历史 | 保存完整原始消息，作为长期历史和上下文恢复的数据源 |
| Redis `WorkingContext` | 保存历史摘要、任务摘要、固定事实、恢复记忆和上下文版本，供当前请求快速读取 |
| `ConversationContextService` | 组装工作上下文；当前问题需要旧信息时，从MongoDB按需恢复相关历史 |
| `ContextBudgetManager` | 估算上下文Token占用并判断是否达到压缩阈值 |
| `ContextCompressionService` | 异步摘要较旧消息、保留最近对话，并更新Redis工作上下文 |
| `RedisConversationLock` | 对同一会话的压缩任务加分布式锁，防止并发覆盖 |

一次完整的上下文生命周期如下：

```mermaid
flowchart LR
    Q["当前问题"] --> C["ConversationContextService"]
    C --> W["读取Redis WorkingContext"]
    C -->|"信息不足时按需恢复"| M[("MongoDB完整历史")]
    W --> P["组装有界Prompt上下文"]
    M --> P
    P --> A["回答或Agent执行"]
    A --> S["保存本轮原始消息到MongoDB"]
    A --> T["更新任务摘要与用户画像"]
    A --> X["异步调度上下文压缩"]
    X --> B{"超过Token阈值？"}
    B -->|否| E["结束，不改写上下文"]
    B -->|是| L["获取Redis会话锁"]
    L --> R["保留最近N轮"]
    L --> H["摘要更早历史"]
    R --> U["生成新WorkingContext版本"]
    H --> U
    U --> W
```

默认策略：

- 上下文预算为8,000 tokens，达到80%时触发压缩判断。
- 压缩后保留最近10轮对话，较早消息进入历史摘要。
- 单次压缩默认超时30秒，会话锁默认有效期2分钟。
- 压缩在回答完成后异步执行，不增加当前请求的主链路等待时间。
- 压缩只收缩活动工作上下文，不删除MongoDB中的完整原始历史。
- Redis、摘要模型或压缩任务异常时采用优雅降级，当前回答和MongoDB历史仍然保留。
- 用户显式偏好优先；系统可异步积累银行、指标、输出格式等画像候选，达到证据和置信度阈值后再应用。

相关配置项：

| 配置 | 默认值 | 说明 |
| --- | ---: | --- |
| `memory.context.max-tokens` | `8000` | 工作上下文Token预算 |
| `memory.context.compression-threshold` | `0.8` | 触发压缩的预算占比 |
| `memory.context.recent-turns` | `10` | 压缩后保留的最近对话轮数 |
| `memory.context.compression-timeout-seconds` | `30` | 摘要任务超时时间 |
| `memory.context.lock-ttl` | `2m` | 同会话压缩锁有效期 |
| `memory.profile.min-evidence` | `3` | 画像候选最少证据数 |
| `memory.profile.min-confidence` | `0.7` | 画像候选最低置信度 |

## 数据与状态

| 存储 | 主要职责 |
| --- | --- |
| MySQL | 用户、会话主数据、文档任务、Agent任务、步骤、事件、Skill审计、检索日志、Prompt版本和反思报告 |
| Redis | 短期上下文、并发状态、用户偏好、待确认指标候选及TTL数据 |
| MongoDB | LangChain4j聊天消息与历史兼容存储 |
| Neo4j | 文档、银行、报告期、指标、指标值、实体与关系 |
| Pinecone | 文档分段向量及元数据 |
| 本地文件系统 | 原始上传文档，默认位于 `data/knowledge/{userId}` |

知识图谱用于系统级共享知识查询；`userId`主要用于上传来源和操作审计。会话、记忆、候选确认及Agent执行记录仍按用户隔离。

## 前端页面

| 路由 | 功能 |
| --- | --- |
| `/login`、`/register` | 用户认证 |
| `/chat` | 智能问答、任务事件和流式结果 |
| `/knowledge/documents` | 文档上传、进度、取消、重解析和删除 |
| `/knowledge/graph` | 图谱筛选、可视化、节点详情和删除 |
| `/agent/operations` | Agent执行、能力、指标、Prompt和反思运维 |

## API概览

除认证和OpenAPI页面外，接口通常要求：

```http
Authorization: Bearer <JWT>
```

| 前缀 | 用途 |
| --- | --- |
| `/auth` | 注册、登录、当前用户和退出 |
| `/conversations` | 会话与消息管理 |
| `/Xiaozhi/chat` | 兼容保留的同步流式聊天入口 |
| `/agent/tasks` | 异步任务创建、状态、SSE、轨迹和取消 |
| `/agent/executions` | Agent执行详情 |
| `/agent/capabilities` | TaskType、Skill和Tool能力目录 |
| `/agent/metrics` | Agent运行指标 |
| `/agent/prompts` | Prompt目录 |
| `/agent/prompts/releases` | Prompt发布、激活和回滚 |
| `/agent/reflection` | Agent反思报告 |
| `/knowledge/documents` | 文档及图谱管理 |
| `/knowledge/vector-migrations` | Pinecone namespace迁移 |
| `/memory` | 上下文、偏好和画像候选 |

Knife4j：<http://localhost:8080/doc.html>

## 目录结构

```text
.
├─ frontend/                         Vue 3前端
├─ services/annual-report-parser/    Python年报解析MCP服务
├─ src/main/java/com/javaai/langchain4j/
│  ├─ agent/                         感知、规划、Skill、编排、审计
│  ├─ auth/                          JWT和Spring Security
│  ├─ conversation/                  会话领域
│  ├─ knowledge/                     文档、图谱、向量和指标补全
│  ├─ memory/                        上下文、偏好和用户画像
│  ├─ mcp/                           年报解析与财务计算MCP客户端
│  ├─ prompt/                        Prompt注册、读取与版本
│  ├─ common/、contract/              公共响应与跨模块契约
│  ├─ user/                          用户领域
│  └─ config/                        OpenAPI等全局配置
├─ src/main/resources/
│  ├─ application.properties
│  ├─ schema.sql
│  ├─ metrics/bank-metrics.json
│  └─ prompts/                       按system、perception、planning、knowledge、memory、reflection分组
├─ data/knowledge/
├─ docker-compose.neo4j.yml
└─ docker-compose.annual-report.yml
```

## 本地启动

### 环境要求

- JDK 17或更高版本。
- Maven 3.9或更高版本。
- Node.js当前LTS版本及npm。
- MySQL 8、Redis、MongoDB。
- Docker（推荐用于Neo4j和Python解析服务）。
- Pinecone API Key。
- DashScope API Key或兼容的模型服务。

### 1. 启动Neo4j和年报解析服务

```powershell
docker compose -f docker-compose.neo4j.yml up -d
docker compose -f docker-compose.annual-report.yml up -d --build
```

MySQL、Redis和MongoDB不在当前Compose文件中，需要单独启动。创建MySQL数据库：

```sql
CREATE DATABASE guiguxiaozhi CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

应用启动时会使用 `src/main/resources/schema.sql` 初始化主要运行表。

### 2. 设置环境变量

PowerShell示例：

```powershell
$env:JWT_SECRET="replace-with-a-long-random-secret"
$env:NEO4J_URI="bolt://localhost:7687"
$env:NEO4J_USERNAME="neo4j"
$env:NEO4J_PASSWORD="replace-with-your-password"
$env:REDIS_HOST="127.0.0.1"
$env:pinecone_api_key="replace-with-your-pinecone-key"
$env:ANNUAL_REPORT_MCP_BASE_URL="http://localhost:8088"
$env:ANNUAL_REPORT_MCP_DOCUMENT_ROOT="file:///data/knowledge"
$env:ANNUAL_REPORT_EXTRACTION_PROVIDER="builtin-mcp" # 可替换为其他 AnnualReportExtractionProvider 的 ID
```

模型、数据库和其他参数可在 `application.properties` 中配置或由环境变量覆盖。不要提交真实API Key、数据库密码、JWT密钥或MCP Token；如果历史中曾出现有效凭据，应立即轮换。

### 3. 启动后端

```powershell
mvn spring-boot:run
```

默认地址：<http://localhost:8080>

### 4. 启动前端

```powershell
Set-Location frontend
npm install
npm run dev
```

生产构建：

```powershell
npm run build
```

## 测试

后端：

```powershell
mvn test
```

前端：

```powershell
Set-Location frontend
npm run build
```

Python解析服务：

```powershell
Set-Location services/annual-report-parser
.\.venv\Scripts\python.exe -m pytest
```

修改指标查询或补图逻辑时，至少覆盖：

- 图谱命中和图谱未命中。
- 同值不同金额单位。
- 缺失单位。
- 冲突候选及去重。
- 自动补图。
- 多候选确认和拒绝写入。
- Neo4j、Pinecone或模型不可用时的降级行为。

## 扩展指南

### 新增指标

在 `src/main/resources/metrics/bank-metrics.json` 中增加标准代码、名称、别名、单位、公式和口径说明，并补充归一化及比较测试。

### 新增Skill

实现 `AgentSkill`，声明稳定的Skill ID、版本、TaskType、输入契约和可验证输出；随后更新能力目录及规划选择规则，并补充成功、空结果、可重试失败和不可重试失败测试。

### 新增Tool

Tool负责确定性的外部操作。优先定义稳定的JSON输入输出契约，并配置超时、认证、错误映射、审计和降级策略。精确指标Neo4j查询工具位于：

```text
src/main/java/com/javaai/langchain4j/agent/tool/KnowledgeGraphMetricLookupTool.java
```

### 新增图谱节点类型

同步更新Neo4j写入/查询仓储、可视化DTO、前端样式、详情面板和节点删除规则。

## 运维与安全

- 生产环境必须使用高强度JWT密钥、HTTPS和独立密钥管理。
- 上传文件路径必须保持在配置的根目录内。
- MCP服务应设置Token并仅暴露在可信网络。
- Agent审计会脱敏常见API Key和Bearer Token，但业务日志仍不应记录完整文档或密钥。
- 重点关注 `agent_execution`、`skill_execution`、`retrieval_log` 和 `answer_evaluation`。
- 删除和重新解析横跨MySQL、Neo4j、Pinecone及文件系统，修改时必须维持幂等性和可恢复性。
- `application.properties` 中出现的任何真实凭据都应迁移到环境变量并立即轮换。

---

接口的精确请求体和响应体以Knife4j/OpenAPI、Controller及DTO源码为准。
