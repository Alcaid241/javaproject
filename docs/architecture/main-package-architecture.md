# Main 生产代码架构图

> 自动生成自 `src/main/java/com/javaai/langchain4j`。每个主包一张图；节点格式为“文件名 — 简要职责”。`src/test` 不在本文范围内。

## 总览

```mermaid
flowchart LR
  APP[AnnualReportAnalysisApplication<br/>Spring Boot 启动入口]
  M_agent["agent<br/>智能体核心：感知、规划、执行、反思、技能与任务编排"]
  APP --> M_agent
  M_auth["auth<br/>认证授权：注册登录、JWT 与 Spring Security"]
  APP --> M_auth
  M_common["common<br/>跨模块通用响应与异常处理"]
  APP --> M_common
  M_config["config<br/>应用级基础配置"]
  APP --> M_config
  M_contract["contract<br/>工具与能力的统一契约"]
  APP --> M_contract
  M_conversation["conversation<br/>会话元数据、消息展示与会话管理"]
  APP --> M_conversation
  M_knowledge["knowledge<br/>年报知识库：导入、抽取、图谱、向量、指标与证据"]
  APP --> M_knowledge
  M_mcp["mcp<br/>MCP 工具协议接入与本地工具注册"]
  APP --> M_mcp
  M_memory["memory<br/>对话记忆、上下文压缩、偏好与工作上下文"]
  APP --> M_memory
  M_prompt["prompt<br/>提示词注册、治理、发布与组装"]
  APP --> M_prompt
  M_user["user<br/>用户实体与用户数据访问"]
  APP --> M_user
```

## agent

智能体核心：感知、规划、执行、反思、技能与任务编排。共 94 个 Java 文件。

```mermaid
flowchart TB
  ROOT_agent["agent<br/>智能体核心：感知、规划、执行、反思、技能与任务编排"]
  subgraph G_agent_1["agent/assistant — 模型接口"]
    N_agent_1_1["BankAnalysisAssistant.java<br/>银行年报分析模型接口"]
    N_agent_1_2["GeneralChatAssistant.java<br/>普通聊天模型接口"]
  end
  ROOT_agent --> G_agent_1
  subgraph G_agent_2["agent/clarification — 目标澄清与待确认状态"]
    N_agent_2_1["GoalClarificationService.java<br/>封装对应领域业务流程"]
    N_agent_2_2["PendingClarification.java<br/>承载 PendingClarification 对应的领域数据或处理规则"]
    N_agent_2_3["PendingClarificationStore.java<br/>保存和读取对应状态数据"]
  end
  ROOT_agent --> G_agent_2
  subgraph G_agent_3["agent/config — 智能体模型与 Bean 配置"]
    N_agent_3_1["AgentModelConfig.java<br/>配置聊天模型、模型接口、记忆 Provider 和知识检索器"]
  end
  ROOT_agent --> G_agent_3
  subgraph G_agent_4["agent/controller — 智能体 HTTP 接口"]
    N_agent_4_1["AgentCapabilityController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_2["AgentExecutionController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_3["AgentMetricsController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_4["AgentPromptController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_5["AgentReflectionController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_6["AgentTaskController.java<br/>提供对应模块的 HTTP 接口"]
    N_agent_4_7["LegacyChatController.java<br/>提供对应模块的 HTTP 接口"]
  end
  ROOT_agent --> G_agent_4
  subgraph G_agent_5["agent/entity — 执行记录持久化实体"]
    N_agent_5_1["AgentExecutionEntity.java<br/>对应数据库持久化实体"]
    N_agent_5_2["AgentStepExecutionEntity.java<br/>对应数据库持久化实体"]
  end
  ROOT_agent --> G_agent_5
  subgraph G_agent_6["agent/mapper — 执行记录数据库 Mapper"]
    N_agent_6_1["AgentExecutionMapper.java<br/>负责数据库映射或对象转换"]
    N_agent_6_2["AgentStepExecutionMapper.java<br/>负责数据库映射或对象转换"]
  end
  ROOT_agent --> G_agent_6
  subgraph G_agent_7["agent/observability — 审计、链路与 Skill 价值观测"]
    N_agent_7_1["AgentAuditService.java<br/>封装对应领域业务流程"]
    N_agent_7_2["AgentEventStore.java<br/>保存和读取对应状态数据"]
    N_agent_7_3["AgentTrace.java<br/>承载 AgentTrace 对应的领域数据或处理规则"]
    N_agent_7_4["AgentTraceService.java<br/>封装对应领域业务流程"]
    N_agent_7_5["SkillCandidate.java<br/>承载 SkillCandidate 对应的领域数据或处理规则"]
    N_agent_7_6["SkillCandidateEvaluator.java<br/>评估执行结果或候选价值"]
  end
  ROOT_agent --> G_agent_7
  subgraph G_agent_8["agent/orchestrator — ReAct 执行编排与状态管理"]
    N_agent_8_1["AgentExecutionDetails.java<br/>承载 AgentExecutionDetails 对应的领域数据或处理规则"]
    N_agent_8_2["AgentExecutionQueryService.java<br/>封装对应领域业务流程"]
    N_agent_8_3["AgentExecutionResult.java<br/>封装处理结果"]
    N_agent_8_4["AgentExecutionStore.java<br/>保存和读取对应状态数据"]
    N_agent_8_5["AgentOrchestrator.java<br/>按执行计划运行 ReAct 循环并汇总结果"]
    N_agent_8_6["ExecutionStatus.java<br/>定义对应流程状态"]
    N_agent_8_7["ReactAction.java<br/>承载 ReactAction 对应的领域数据或处理规则"]
    N_agent_8_8["ReactDecision.java<br/>承载 ReactDecision 对应的领域数据或处理规则"]
    N_agent_8_9["ReactDecisionEngine.java<br/>承载 ReactDecisionEngine 对应的领域数据或处理规则"]
    N_agent_8_10["ReactExecutionPolicy.java<br/>定义执行、重试或容错策略"]
  end
  ROOT_agent --> G_agent_8
  subgraph G_agent_9["agent — 模块文件"]
    N_agent_9_1["package-info.java<br/>包级职责与边界说明"]
  end
  ROOT_agent --> G_agent_9
  subgraph G_agent_10["agent/perception — 意图、安全、领域和上下文语义感知"]
    N_agent_10_1["DomainType.java<br/>定义对应领域类型枚举"]
    N_agent_10_2["GoalResolutionStatus.java<br/>定义对应流程状态"]
    N_agent_10_3["IntentType.java<br/>定义对应领域类型枚举"]
    N_agent_10_4["OutputFormat.java<br/>承载 OutputFormat 对应的领域数据或处理规则"]
    N_agent_10_5["PerceptionAssistant.java<br/>定义对应模型调用接口"]
    N_agent_10_6["PerceptionFunnelResult.java<br/>封装处理结果"]
    N_agent_10_7["PerceptionResult.java<br/>封装处理结果"]
    N_agent_10_8["PerceptionSafetyGuard.java<br/>承载 PerceptionSafetyGuard 对应的领域数据或处理规则"]
    N_agent_10_9["PerceptionService.java<br/>基于最新消息和完整上下文完成统一语义感知"]
    N_agent_10_10["PerceptionStageTrace.java<br/>承载 PerceptionStageTrace 对应的领域数据或处理规则"]
    N_agent_10_11["ProfessionalPerceptionStage.java<br/>识别专业意图、查询目标和上下文指代"]
    N_agent_10_12["RequestRoute.java<br/>承载 RequestRoute 对应的领域数据或处理规则"]
    N_agent_10_13["ResolvedConversationGoal.java<br/>承载 ResolvedConversationGoal 对应的领域数据或处理规则"]
    N_agent_10_14["RiskLevel.java<br/>承载 RiskLevel 对应的领域数据或处理规则"]
    N_agent_10_15["SafetyPerceptionStage.java<br/>识别恶意请求和安全风险"]
    N_agent_10_16["SlotOperation.java<br/>承载 SlotOperation 对应的领域数据或处理规则"]
    N_agent_10_17["SlotResolution.java<br/>承载 SlotResolution 对应的领域数据或处理规则"]
    N_agent_10_18["SlotSource.java<br/>承载 SlotSource 对应的领域数据或处理规则"]
  end
  ROOT_agent --> G_agent_10
  subgraph G_agent_11["agent/planning — 任务规划、能力选择与计划优化"]
    N_agent_11_1["AtomicTask.java<br/>承载 AtomicTask 对应的领域数据或处理规则"]
    N_agent_11_2["ExecutionPlan.java<br/>承载 ExecutionPlan 对应的领域数据或处理规则"]
    N_agent_11_3["ExecutionPlanOptimizer.java<br/>合并重复步骤并裁剪无效规划节点"]
    N_agent_11_4["PlanningAssistant.java<br/>定义对应模型调用接口"]
    N_agent_11_5["PlanningCapability.java<br/>承载 PlanningCapability 对应的领域数据或处理规则"]
    N_agent_11_6["PlanningCapabilityCatalog.java<br/>维护可用能力或工具目录"]
    N_agent_11_7["PlanningService.java<br/>调用规划模型生成最小可执行计划"]
    N_agent_11_8["TaskStatus.java<br/>定义对应流程状态"]
    N_agent_11_9["TaskType.java<br/>定义对应领域类型枚举"]
  end
  ROOT_agent --> G_agent_11
  subgraph G_agent_12["agent/reflection — 执行后反思与改进建议"]
    N_agent_12_1["ReflectionEvaluator.java<br/>评估执行结果或候选价值"]
    N_agent_12_2["ReflectionMetrics.java<br/>记录和汇总运行指标"]
    N_agent_12_3["ReflectionRecommendation.java<br/>承载 ReflectionRecommendation 对应的领域数据或处理规则"]
    N_agent_12_4["ReflectionReport.java<br/>封装分析或反思报告"]
    N_agent_12_5["ReflectionService.java<br/>汇总执行指标并生成反思报告"]
  end
  ROOT_agent --> G_agent_12
  subgraph G_agent_13["agent/resilience — 重试、熔断与故障分类"]
    N_agent_13_1["CircuitBreakerRegistry.java<br/>注册、发现并管理对应组件"]
    N_agent_13_2["FailureClassifier.java<br/>承载 FailureClassifier 对应的领域数据或处理规则"]
    N_agent_13_3["FailureType.java<br/>定义对应领域类型枚举"]
    N_agent_13_4["SkillResilienceConfig.java<br/>集中声明对应模块配置和 Spring Bean"]
    N_agent_13_5["SkillRetryPolicy.java<br/>定义执行、重试或容错策略"]
  end
  ROOT_agent --> G_agent_13
  subgraph G_agent_14["agent/skill — Skill 契约、注册与上下文"]
    N_agent_14_1["AgentSkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_14_2["SkillCatalogValidator.java<br/>校验对应对象的完整性和有效性"]
    N_agent_14_3["SkillContext.java<br/>承载处理过程所需上下文"]
    N_agent_14_4["SkillDescriptor.java<br/>描述工具、Skill 或提示词元数据"]
    N_agent_14_5["SkillManifest.java<br/>声明 Skill 的能力和版本元数据"]
    N_agent_14_6["SkillRegistry.java<br/>注册、发现并管理对应组件"]
    N_agent_14_7["SkillResult.java<br/>封装处理结果"]
  end
  ROOT_agent --> G_agent_14
  subgraph G_agent_15["agent/skill/builtin — 内置年报分析 Skill"]
    N_agent_15_1["AverageGrowthRateWorkflowSkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_15_2["BuiltInSkillConfig.java<br/>集中声明对应模块配置和 Spring Bean"]
    N_agent_15_3["DocumentLocateSkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_15_4["GraphQuerySkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_15_5["ObservationProcessingSkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_15_6["ProfessionalMetricQuerySkill.java<br/>实现可注册、可编排的对应能力"]
    N_agent_15_7["SemanticSearchSkill.java<br/>实现可注册、可编排的对应能力"]
  end
  ROOT_agent --> G_agent_15
  subgraph G_agent_16["agent/task — 任务入口、事件和取消控制"]
    N_agent_16_1["AgentCancellationRegistry.java<br/>注册、发现并管理对应组件"]
    N_agent_16_2["AgentEventType.java<br/>定义对应领域类型枚举"]
    N_agent_16_3["AgentTaskCreated.java<br/>承载 AgentTaskCreated 对应的领域数据或处理规则"]
    N_agent_16_4["AgentTaskEvent.java<br/>描述任务生命周期事件"]
    N_agent_16_5["AgentTaskEventBus.java<br/>承载 AgentTaskEventBus 对应的领域数据或处理规则"]
    N_agent_16_6["AgentTaskRequest.java<br/>封装接口请求参数"]
    N_agent_16_7["AgentTaskService.java<br/>任务总入口，串联路由、感知、规划、执行和回答"]
  end
  ROOT_agent --> G_agent_16
  subgraph G_agent_17["agent/tool — 智能体工具适配"]
    N_agent_17_1["AgentTool.java<br/>实现可调用的对应工具"]
    N_agent_17_2["KnowledgeGraphMetricLookupTool.java<br/>按银行、年份和指标查询图谱数值"]
  end
  ROOT_agent --> G_agent_17
```

## auth

认证授权：注册登录、JWT 与 Spring Security。共 12 个 Java 文件。

```mermaid
flowchart TB
  ROOT_auth["auth<br/>认证授权：注册登录、JWT 与 Spring Security"]
  subgraph G_auth_1["auth/controller — 认证 HTTP 接口"]
    N_auth_1_1["AuthController.java<br/>提供注册、登录和当前用户接口"]
  end
  ROOT_auth --> G_auth_1
  subgraph G_auth_2["auth/dto — 认证请求/响应对象"]
    N_auth_2_1["LoginRequest.java<br/>封装接口请求参数"]
    N_auth_2_2["LoginResponse.java<br/>封装接口响应数据"]
    N_auth_2_3["RegisterRequest.java<br/>封装接口请求参数"]
    N_auth_2_4["UserResponse.java<br/>封装接口响应数据"]
  end
  ROOT_auth --> G_auth_2
  subgraph G_auth_3["auth — 模块文件"]
    N_auth_3_1["package-info.java<br/>包级职责与边界说明"]
  end
  ROOT_auth --> G_auth_3
  subgraph G_auth_4["auth/security — JWT 和安全过滤链"]
    N_auth_4_1["JsonAccessDeniedHandler.java<br/>承载 JsonAccessDeniedHandler 对应的领域数据或处理规则"]
    N_auth_4_2["JsonAuthenticationEntryPoint.java<br/>承载 JsonAuthenticationEntryPoint 对应的领域数据或处理规则"]
    N_auth_4_3["JwtAuthenticationFilter.java<br/>从请求令牌恢复登录用户"]
    N_auth_4_4["JwtService.java<br/>生成、解析和校验 JWT"]
    N_auth_4_5["SecurityConfig.java<br/>配置鉴权规则、过滤器与密码编码器"]
  end
  ROOT_auth --> G_auth_4
  subgraph G_auth_5["auth/service — 认证业务逻辑"]
    N_auth_5_1["AuthService.java<br/>处理注册、登录、密码校验和令牌签发"]
  end
  ROOT_auth --> G_auth_5
```

## common

跨模块通用响应与异常处理。共 2 个 Java 文件。

```mermaid
flowchart TB
  ROOT_common["common<br/>跨模块通用响应与异常处理"]
  subgraph G_common_1["common — 模块文件"]
    N_common_1_1["ApiResponse.java<br/>统一 API 响应结构"]
    N_common_1_2["GlobalExceptionHandler.java<br/>统一转换业务和系统异常"]
  end
  ROOT_common --> G_common_1
```

## config

应用级基础配置。共 1 个 Java 文件。

```mermaid
flowchart TB
  ROOT_config["config<br/>应用级基础配置"]
  subgraph G_config_1["config — 模块文件"]
    N_config_1_1["OpenApiConfig.java<br/>配置 OpenAPI/Swagger 文档"]
  end
  ROOT_config --> G_config_1
```

## contract

工具与能力的统一契约。共 3 个 Java 文件。

```mermaid
flowchart TB
  ROOT_contract["contract<br/>工具与能力的统一契约"]
  subgraph G_contract_1["contract — 模块文件"]
    N_contract_1_1["ToolDescriptor.java<br/>描述工具、Skill 或提示词元数据"]
    N_contract_1_2["UnifiedToolCatalog.java<br/>聚合 Skill、Agent Tool 与 MCP Tool 元数据"]
    N_contract_1_3["VersionedContract.java<br/>承载 VersionedContract 对应的领域数据或处理规则"]
  end
  ROOT_contract --> G_contract_1
```

## conversation

会话元数据、消息展示与会话管理。共 8 个 Java 文件。

```mermaid
flowchart TB
  ROOT_conversation["conversation<br/>会话元数据、消息展示与会话管理"]
  subgraph G_conversation_1["conversation/controller — 会话 HTTP 接口"]
    N_conversation_1_1["ConversationController.java<br/>提供会话创建、列表、消息、置顶和删除接口"]
  end
  ROOT_conversation --> G_conversation_1
  subgraph G_conversation_2["conversation/dto — 会话响应对象"]
    N_conversation_2_1["ConversationMessageResponse.java<br/>封装接口响应数据"]
    N_conversation_2_2["ConversationResponse.java<br/>封装接口响应数据"]
  end
  ROOT_conversation --> G_conversation_2
  subgraph G_conversation_3["conversation/entity — 会话领域/持久化实体"]
    N_conversation_3_1["ChatConversation.java<br/>承载 ChatConversation 对应的领域数据或处理规则"]
  end
  ROOT_conversation --> G_conversation_3
  subgraph G_conversation_4["conversation/mapper — 会话数据库 Mapper"]
    N_conversation_4_1["ChatConversationMapper.java<br/>负责数据库映射或对象转换"]
  end
  ROOT_conversation --> G_conversation_4
  subgraph G_conversation_5["conversation — 模块文件"]
    N_conversation_5_1["package-info.java<br/>包级职责与边界说明"]
  end
  ROOT_conversation --> G_conversation_5
  subgraph G_conversation_6["conversation/service — 会话业务与消息转换"]
    N_conversation_6_1["ConversationMessageMapper.java<br/>将模型消息转换为前端展示消息"]
    N_conversation_6_2["ConversationService.java<br/>管理会话元数据并校验会话归属"]
  end
  ROOT_conversation --> G_conversation_6
```

## knowledge

年报知识库：导入、抽取、图谱、向量、指标与证据。共 69 个 Java 文件。

```mermaid
flowchart TB
  ROOT_knowledge["knowledge<br/>年报知识库：导入、抽取、图谱、向量、指标与证据"]
  subgraph G_knowledge_1["knowledge/assistant — 知识抽取模型接口"]
    N_knowledge_1_1["MetricValueRecallExtractor.java<br/>从输入中抽取结构化信息"]
  end
  ROOT_knowledge --> G_knowledge_1
  subgraph G_knowledge_2["knowledge/config — 知识库 Bean、迁移与线程池配置"]
    N_knowledge_2_1["EmbeddingStoreConfig.java<br/>配置向量模型、向量库和混合知识检索器"]
    N_knowledge_2_2["KnowledgeMetricValueMigration.java<br/>执行存量数据结构迁移"]
    N_knowledge_2_3["KnowledgeSchemaMigration.java<br/>执行存量数据结构迁移"]
    N_knowledge_2_4["KnowledgeTaskConfig.java<br/>集中声明对应模块配置和 Spring Bean"]
  end
  ROOT_knowledge --> G_knowledge_2
  subgraph G_knowledge_3["knowledge/controller — 知识文档与向量迁移接口"]
    N_knowledge_3_1["KnowledgeDocumentController.java<br/>提供年报上传、处理状态、取消和删除接口"]
    N_knowledge_3_2["KnowledgeVectorMigrationController.java<br/>提供对应模块的 HTTP 接口"]
  end
  ROOT_knowledge --> G_knowledge_3
  subgraph G_knowledge_4["knowledge/dto — 知识查询和展示对象"]
    N_knowledge_4_1["BankMetricPoint.java<br/>承载 BankMetricPoint 对应的领域数据或处理规则"]
    N_knowledge_4_2["GraphEvidence.java<br/>承载 GraphEvidence 对应的领域数据或处理规则"]
    N_knowledge_4_3["KnowledgeDocumentResponse.java<br/>封装接口响应数据"]
    N_knowledge_4_4["KnowledgeGraphVisualizationResponse.java<br/>封装接口响应数据"]
    N_knowledge_4_5["VectorMigrationResult.java<br/>封装处理结果"]
  end
  ROOT_knowledge --> G_knowledge_4
  subgraph G_knowledge_5["knowledge/entity — 知识任务与文档持久化实体"]
    N_knowledge_5_1["KnowledgeChunkTaskEntity.java<br/>对应数据库持久化实体"]
    N_knowledge_5_2["KnowledgeDocumentEntity.java<br/>对应数据库持久化实体"]
  end
  ROOT_knowledge --> G_knowledge_5
  subgraph G_knowledge_6["knowledge/evidence — 多路召回证据模型与聚合"]
    N_knowledge_6_1["EvidenceSource.java<br/>承载 EvidenceSource 对应的领域数据或处理规则"]
    N_knowledge_6_2["HybridKnowledgeRetriever.java<br/>融合图谱、指标与向量召回证据"]
    N_knowledge_6_3["KnowledgeEvidence.java<br/>承载 KnowledgeEvidence 对应的领域数据或处理规则"]
  end
  ROOT_knowledge --> G_knowledge_6
  subgraph G_knowledge_7["knowledge/mapper — 知识任务/文档数据库 Mapper"]
    N_knowledge_7_1["KnowledgeChunkTaskMapper.java<br/>负责数据库映射或对象转换"]
    N_knowledge_7_2["KnowledgeDocumentMapper.java<br/>负责数据库映射或对象转换"]
  end
  ROOT_knowledge --> G_knowledge_7
  subgraph G_knowledge_8["knowledge/metric — 银行指标字典、匹配与单位归一化"]
    N_knowledge_8_1["BankMetricDefinition.java<br/>承载 BankMetricDefinition 对应的领域数据或处理规则"]
    N_knowledge_8_2["MetricDictionary.java<br/>承载 MetricDictionary 对应的领域数据或处理规则"]
    N_knowledge_8_3["MetricMatch.java<br/>承载 MetricMatch 对应的领域数据或处理规则"]
    N_knowledge_8_4["MetricMatchStatus.java<br/>定义对应流程状态"]
    N_knowledge_8_5["MetricNormalizationResult.java<br/>封装处理结果"]
    N_knowledge_8_6["MetricNormalizer.java<br/>归一化指标名称、数值或单位"]
    N_knowledge_8_7["MetricQuery.java<br/>承载 MetricQuery 对应的领域数据或处理规则"]
    N_knowledge_8_8["MetricValueUnitNormalizer.java<br/>归一化指标名称、数值或单位"]
  end
  ROOT_knowledge --> G_knowledge_8
  subgraph G_knowledge_9["knowledge/model — 抽取、召回、任务和图谱领域模型"]
    N_knowledge_9_1["ExtractedMetricValue.java<br/>承载 ExtractedMetricValue 对应的领域数据或处理规则"]
    N_knowledge_9_2["KnowledgeDocumentStatus.java<br/>定义对应流程状态"]
    N_knowledge_9_3["KnowledgeDocumentTask.java<br/>承载 KnowledgeDocumentTask 对应的领域数据或处理规则"]
    N_knowledge_9_4["KnowledgeVectorSegment.java<br/>承载 KnowledgeVectorSegment 对应的领域数据或处理规则"]
    N_knowledge_9_5["PendingMetricCandidate.java<br/>承载 PendingMetricCandidate 对应的领域数据或处理规则"]
    N_knowledge_9_6["RecalledMetricValue.java<br/>承载 RecalledMetricValue 对应的领域数据或处理规则"]
    N_knowledge_9_7["VectorRecallMatch.java<br/>承载 VectorRecallMatch 对应的领域数据或处理规则"]
  end
  ROOT_knowledge --> G_knowledge_9
  subgraph G_knowledge_10["knowledge — 模块文件"]
    N_knowledge_10_1["package-info.java<br/>包级职责与边界说明"]
  end
  ROOT_knowledge --> G_knowledge_10
  subgraph G_knowledge_11["knowledge/repository — 图数据库指标与知识访问"]
    N_knowledge_11_1["BankMetricSeriesRepository.java<br/>封装对应数据源访问"]
    N_knowledge_11_2["KnowledgeGraphRepository.java<br/>封装对应数据源访问"]
  end
  ROOT_knowledge --> G_knowledge_11
  subgraph G_knowledge_12["knowledge/retriever — LangChain4j 知识内容检索器"]
    N_knowledge_12_1["Neo4jKnowledgeContentRetriever.java<br/>向模型提供 Neo4j/混合知识上下文"]
  end
  ROOT_knowledge --> G_knowledge_12
  subgraph G_knowledge_13["knowledge/service — 知识导入、抽取、索引、查询与维护服务"]
    N_knowledge_13_1["KnowledgeChunkTaskStore.java<br/>保存和读取对应状态数据"]
    N_knowledge_13_2["KnowledgeDocumentDeletionService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_3["KnowledgeDocumentService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_4["KnowledgeGraphIngestionProcessor.java<br/>执行年报分块、抽取并写入知识图谱"]
    N_knowledge_13_5["KnowledgeGraphNodeDeletionService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_6["KnowledgeGraphQueryService.java<br/>查询图谱中的实体、关系和指标证据"]
    N_knowledge_13_7["KnowledgeGraphVisualizationService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_8["KnowledgeSourceExtractor.java<br/>从输入中抽取结构化信息"]
    N_knowledge_13_9["KnowledgeTaskCoordinator.java<br/>协调异步知识导入任务及生命周期"]
    N_knowledge_13_10["KnowledgeTaskRecoveryService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_11["KnowledgeTaskStore.java<br/>保存和读取对应状态数据"]
    N_knowledge_13_12["KnowledgeVectorIdGenerator.java<br/>承载 KnowledgeVectorIdGenerator 对应的领域数据或处理规则"]
    N_knowledge_13_13["KnowledgeVectorIndexer.java<br/>构建并维护向量索引"]
    N_knowledge_13_14["KnowledgeVectorMigrationService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_15["KnowledgeVectorMigrationWriter.java<br/>将处理结果写入目标存储"]
    N_knowledge_13_16["KnowledgeVectorRecordFactory.java<br/>承载 KnowledgeVectorRecordFactory 对应的领域数据或处理规则"]
    N_knowledge_13_17["KnowledgeVectorRetriever.java<br/>检索并返回相关知识或上下文"]
    N_knowledge_13_18["MetricCandidateConfirmationService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_19["MetricCandidateResponseService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_20["MetricGraphCompletionService.java<br/>封装对应领域业务流程"]
    N_knowledge_13_21["MetricQueryRecallService.java<br/>召回并排序银行指标候选值"]
    N_knowledge_13_22["PendingMetricCandidateStore.java<br/>保存和读取对应状态数据"]
  end
  ROOT_knowledge --> G_knowledge_13
  subgraph G_knowledge_14["knowledge/skill — 年报知识导入 Skill 与候选校验"]
    N_knowledge_14_1["AnnualReportMetricCandidateStore.java<br/>保存和读取对应状态数据"]
    N_knowledge_14_2["AnnualReportMetricCandidateValidator.java<br/>校验对应对象的完整性和有效性"]
    N_knowledge_14_3["BankAnnualReportIngestionSkill.java<br/>实现银行年报解析与指标候选准备"]
    N_knowledge_14_4["KnowledgeIngestionSkill.java<br/>实现可注册、可编排的对应能力"]
    N_knowledge_14_5["KnowledgeIngestionSkillRegistry.java<br/>注册、发现并管理对应组件"]
    N_knowledge_14_6["PreparedIngestionDocument.java<br/>承载 PreparedIngestionDocument 对应的领域数据或处理规则"]
    N_knowledge_14_7["ValidatedMetricCandidate.java<br/>承载 ValidatedMetricCandidate 对应的领域数据或处理规则"]
  end
  ROOT_knowledge --> G_knowledge_14
  subgraph G_knowledge_15["knowledge/validation — 答案与证据校验"]
    N_knowledge_15_1["AnswerValidationService.java<br/>封装对应领域业务流程"]
    N_knowledge_15_2["EvidenceValidationSkill.java<br/>实现可注册、可编排的对应能力"]
  end
  ROOT_knowledge --> G_knowledge_15
```

## mcp

MCP 工具协议接入与本地工具注册。共 8 个 Java 文件。

```mermaid
flowchart TB
  ROOT_mcp["mcp<br/>MCP 工具协议接入与本地工具注册"]
  subgraph G_mcp_1["mcp — 模块文件"]
    N_mcp_1_1["AnnualReportMcpProcessManager.java<br/>管理内嵌年报 MCP 子进程生命周期"]
    N_mcp_1_2["FinancialCalculatorMcpTool.java<br/>提供财务数值计算 MCP 工具"]
    N_mcp_1_3["McpSseToolClient.java<br/>承载 McpSseToolClient 对应的领域数据或处理规则"]
    N_mcp_1_4["McpToolClient.java<br/>承载 McpToolClient 对应的领域数据或处理规则"]
    N_mcp_1_5["McpToolRequest.java<br/>封装接口请求参数"]
    N_mcp_1_6["McpToolResult.java<br/>封装处理结果"]
    N_mcp_1_7["package-info.java<br/>包级职责与边界说明"]
    N_mcp_1_8["SimpleMcpTool.java<br/>实现可调用的对应工具"]
  end
  ROOT_mcp --> G_mcp_1
```

## memory

对话记忆、上下文压缩、偏好与工作上下文。共 26 个 Java 文件。

```mermaid
flowchart TB
  ROOT_memory["memory<br/>对话记忆、上下文压缩、偏好与工作上下文"]
  subgraph G_memory_1["memory — 模块文件"]
    N_memory_1_1["ContextBudgetManager.java<br/>按模型上下文上限计算 80% 压缩阈值"]
    N_memory_1_2["ContextCompressionAssistant.java<br/>定义对应模型调用接口"]
    N_memory_1_3["ContextCompressionService.java<br/>回答后异步检查阈值并压缩较早消息"]
    N_memory_1_4["ConversationContextService.java<br/>组装摘要、最近十轮和相关历史形成完整上下文"]
    N_memory_1_5["ConversationHistorySearchService.java<br/>封装对应领域业务流程"]
    N_memory_1_6["ConversationSummary.java<br/>承载 ConversationSummary 对应的领域数据或处理规则"]
    N_memory_1_7["MemoryController.java<br/>提供对应模块的 HTTP 接口"]
    N_memory_1_8["MemoryHit.java<br/>承载 MemoryHit 对应的领域数据或处理规则"]
    N_memory_1_9["package-info.java<br/>包级职责与边界说明"]
    N_memory_1_10["RedisConversationLock.java<br/>承载 RedisConversationLock 对应的领域数据或处理规则"]
    N_memory_1_11["RedisWorkingContextStore.java<br/>保存和读取对应状态数据"]
    N_memory_1_12["SemanticConversationContext.java<br/>承载处理过程所需上下文"]
    N_memory_1_13["SemanticConversationContextService.java<br/>按最新消息检索语义相关的历史上下文"]
    N_memory_1_14["TaskSummaryService.java<br/>封装对应领域业务流程"]
    N_memory_1_15["UserAnalysisPreference.java<br/>承载 UserAnalysisPreference 对应的领域数据或处理规则"]
    N_memory_1_16["UserPreferenceService.java<br/>读取和更新用户年报分析偏好"]
    N_memory_1_17["UserProfileCandidate.java<br/>承载 UserProfileCandidate 对应的领域数据或处理规则"]
    N_memory_1_18["UserProfileInferenceService.java<br/>封装对应领域业务流程"]
    N_memory_1_19["WorkingContext.java<br/>承载处理过程所需上下文"]
    N_memory_1_20["WorkingContextStore.java<br/>保存和读取对应状态数据"]
  end
  ROOT_memory --> G_memory_1
  subgraph G_memory_2["memory/dto — 记忆模块请求对象"]
    N_memory_2_1["PreferenceUpdateRequest.java<br/>封装接口请求参数"]
  end
  ROOT_memory --> G_memory_2
  subgraph G_memory_3["memory/entity — 聊天记忆与偏好持久化实体"]
    N_memory_3_1["ChatMemoryDocument.java<br/>承载 ChatMemoryDocument 对应的领域数据或处理规则"]
    N_memory_3_2["UserAnalysisPreferenceEntity.java<br/>对应数据库持久化实体"]
  end
  ROOT_memory --> G_memory_3
  subgraph G_memory_4["memory/mapper — 用户偏好数据库 Mapper"]
    N_memory_4_1["UserAnalysisPreferenceMapper.java<br/>负责数据库映射或对象转换"]
  end
  ROOT_memory --> G_memory_4
  subgraph G_memory_5["memory/store — MongoDB/Redis 聊天记忆存储"]
    N_memory_5_1["MongoChatMemoryStore.java<br/>在 MongoDB 持久化完整聊天消息"]
    N_memory_5_2["RedisBackedChatMemoryStore.java<br/>以 Redis 为热存储并回写持久记忆"]
  end
  ROOT_memory --> G_memory_5
```

## prompt

提示词注册、治理、发布与组装。共 11 个 Java 文件。

```mermaid
flowchart TB
  ROOT_prompt["prompt<br/>提示词注册、治理、发布与组装"]
  subgraph G_prompt_1["prompt — 模块文件"]
    N_prompt_1_1["BankAgentPromptService.java<br/>组装银行智能体所需系统提示词"]
    N_prompt_1_2["ClasspathPromptRegistry.java<br/>从 classpath 加载并缓存版本化提示词"]
    N_prompt_1_3["package-info.java<br/>包级职责与边界说明"]
    N_prompt_1_4["PromptDescriptor.java<br/>描述工具、Skill 或提示词元数据"]
    N_prompt_1_5["PromptGovernanceEntry.java<br/>承载 PromptGovernanceEntry 对应的领域数据或处理规则"]
    N_prompt_1_6["PromptGovernanceService.java<br/>维护提示词状态、用途与治理目录"]
    N_prompt_1_7["PromptRegistry.java<br/>注册、发现并管理对应组件"]
    N_prompt_1_8["PromptRelease.java<br/>承载 PromptRelease 对应的领域数据或处理规则"]
    N_prompt_1_9["PromptReleaseRequest.java<br/>封装接口请求参数"]
    N_prompt_1_10["PromptReleaseService.java<br/>管理提示词发布版本"]
    N_prompt_1_11["PromptUsage.java<br/>承载 PromptUsage 对应的领域数据或处理规则"]
  end
  ROOT_prompt --> G_prompt_1
```

## user

用户实体与用户数据访问。共 3 个 Java 文件。

```mermaid
flowchart TB
  ROOT_user["user<br/>用户实体与用户数据访问"]
  subgraph G_user_1["user/entity — 用户持久化实体"]
    N_user_1_1["User.java<br/>承载 User 对应的领域数据或处理规则"]
  end
  ROOT_user --> G_user_1
  subgraph G_user_2["user/mapper — 用户数据库 Mapper"]
    N_user_2_1["UserMapper.java<br/>负责数据库映射或对象转换"]
  end
  ROOT_user --> G_user_2
  subgraph G_user_3["user/service — 用户查询与维护服务"]
    N_user_3_1["UserService.java<br/>查询和维护用户信息"]
  end
  ROOT_user --> G_user_3
```

