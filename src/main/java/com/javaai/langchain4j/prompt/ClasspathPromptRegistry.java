/** 文件职责：维护对应能力的注册、发现和元数据目录。 */
package com.javaai.langchain4j.prompt;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Prompt 的统一读取和组合入口。
 *
 * <p>默认版本从 classpath 加载；数据库存在已激活发布版本时优先使用数据库内容。同时记录各 Prompt 的运行时使用次数，供治理接口检查未使用或未发布的模块。
 */
@Component
public class ClasspathPromptRegistry implements PromptRegistry {

  private final Map<String, PromptDescriptor> descriptors;
  private final Map<String, String> contents;
  private final PromptReleaseService releases;
  private final java.util.concurrent.ConcurrentMap<String, java.util.concurrent.atomic.LongAdder>
      usage = new java.util.concurrent.ConcurrentHashMap<>();

  public ClasspathPromptRegistry() {
    this(null);
  }

  @Autowired
  public ClasspathPromptRegistry(PromptReleaseService releases) {
    this.releases = releases;
    this.descriptors = definitions();
    this.contents = loadAll(descriptors);
  }

  @Override
  public String get(String promptId) {
    usage
        .computeIfAbsent(promptId, ignored -> new java.util.concurrent.atomic.LongAdder())
        .increment();
    if (!descriptors.containsKey(promptId))
      throw new IllegalArgumentException("Prompt不存在: " + promptId);
    if (releases != null) {
      Optional<PromptRelease> active = releases.active(promptId);
      if (active.isPresent()) return active.get().content();
    }
    String content = contents.get(promptId);
    if (content == null) throw new IllegalArgumentException("Prompt不存在: " + promptId);
    return content;
  }

  @Override
  public String get(String promptId, String version) {
    if (releases != null) {
      Optional<PromptRelease> release = releases.find(promptId, version);
      if (release.isPresent()) return release.get().content();
    }
    PromptDescriptor descriptor = descriptor(promptId);
    if (!descriptor.version().equals(version)) {
      throw new IllegalArgumentException(
          "Prompt版本不存在: " + promptId + "@" + version + "，当前版本为 " + descriptor.version());
    }
    return get(promptId);
  }

  @Override
  public String compose(List<String> promptIds) {
    if (promptIds == null || promptIds.isEmpty()) {
      throw new IllegalArgumentException("Prompt组合不能为空");
    }
    return promptIds.stream()
        .map(this::get)
        .map(String::trim)
        .reduce((left, right) -> left + "\n\n" + right)
        .orElseThrow();
  }

  @Override
  public PromptDescriptor descriptor(String promptId) {
    PromptDescriptor descriptor = descriptors.get(promptId);
    if (descriptor == null) throw new IllegalArgumentException("Prompt不存在: " + promptId);
    if (releases != null) {
      Optional<PromptRelease> active = releases.active(promptId);
      if (active.isPresent())
        return new PromptDescriptor(
            promptId, active.get().version(), "database:prompt_release", descriptor.purpose());
    }
    return descriptor;
  }

  @Override
  public List<PromptDescriptor> descriptors() {
    return descriptors.keySet().stream().map(this::descriptor).toList();
  }

  @Override
  public List<PromptUsage> usage() {
    return descriptors.keySet().stream()
        .map(
            id -> {
              var counter = usage.get(id);
              long count = counter == null ? 0 : counter.sum();
              return new PromptUsage(descriptor(id), count, count > 0);
            })
        .toList();
  }

  private Map<String, PromptDescriptor> definitions() {
    Map<String, PromptDescriptor> result = new LinkedHashMap<>();
    register(
        result, "system.bank-agent-role", "1.0.0", "prompts/system/bank-agent-role.md", "银行年报助手角色");
    register(
        result,
        "system.domain-boundary",
        "2.0.0",
        "prompts/system/domain-boundary.md",
        "软领域路由与澄清规则");
    register(
        result,
        "system.evidence-policy",
        "1.0.0",
        "prompts/system/evidence-policy.md",
        "事实、计算与证据规则");
    register(
        result,
        "system.metric-evidence-adjudication",
        "1.0.0",
        "prompts/system/metric-evidence-adjudication.md",
        "多候选指标值的原文证据裁决规则");
    register(result, "system.safety-policy", "1.0.0", "prompts/system/safety-policy.md", "安全与合规边界");
    register(
        result,
        "system.response-policy",
        "2.0.0",
        "prompts/system/response-policy.md",
        "软约束回答组织规则");
    register(
        result,
        "perception.intent-classifier",
        "2.1.0",
        "prompts/perception/intent-classifier.md",
        "宽松意图和可选参数识别");
    register(
        result,
        "planning.task-planner",
        "2.1.0",
        "prompts/planning/task-planner.md",
        "无默认银行和年份的原子任务规划");
    register(
        result,
        "execution.query-rewriter",
        "1.0.0",
        "prompts/reflection/query-rewriter.md",
        "检索查询改写");
    register(
        result,
        "memory.conversation-summary",
        "1.0.0",
        "prompts/memory/conversation-summary.md",
        "对话压缩摘要");
    register(
        result,
        "system.final-answer-context",
        "1.0.0",
        "prompts/system/final-answer-context.md",
        "Final answer runtime context envelope");
    register(
        result,
        "system.general-chat",
        "1.0.0",
        "prompts/system/general-chat.md",
        "General conversation policy");
    return Map.copyOf(result);
  }

  private void register(
      Map<String, PromptDescriptor> target,
      String id,
      String version,
      String resource,
      String purpose) {
    target.put(id, new PromptDescriptor(id, version, resource, purpose));
  }

  private Map<String, String> loadAll(Map<String, PromptDescriptor> definitions) {
    Map<String, String> result = new LinkedHashMap<>();
    definitions
        .values()
        .forEach(
            descriptor -> {
              ClassPathResource resource = new ClassPathResource(descriptor.resource());
              try {
                String content = resource.getContentAsString(StandardCharsets.UTF_8);
                if (content.isBlank()) {
                  throw new IllegalStateException("Prompt内容为空: " + descriptor.id());
                }
                result.put(descriptor.id(), content);
              } catch (IOException exception) {
                throw new IllegalStateException(
                    "无法加载Prompt: " + descriptor.id() + " -> " + descriptor.resource(), exception);
              }
            });
    return Map.copyOf(result);
  }
}
