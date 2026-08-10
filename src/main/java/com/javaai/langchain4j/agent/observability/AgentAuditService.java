/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.agent.observability;

import com.javaai.langchain4j.agent.skill.SkillResult;
import com.javaai.langchain4j.memory.ContextBudgetManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AgentAuditService {
  private final JdbcTemplate jdbc;
  private final ContextBudgetManager budget;
  private final String modelName;
  private final String promptVersion;

  public AgentAuditService(
      JdbcTemplate jdbc,
      ContextBudgetManager budget,
      @Value("${langchain4j.community.dashscope.streaming-chat-model.model-name:qwen-plus}")
          String modelName,
      @Value("${agent.prompt.version:bank-agent-v1}") String promptVersion) {
    this.jdbc = jdbc;
    this.budget = budget;
    this.modelName = modelName;
    this.promptVersion = promptVersion;
  }

  public void skill(
      String executionId,
      String stepId,
      String skillId,
      String inputSummary,
      int attempt,
      long duration,
      SkillResult result,
      String retryReason) {
    skill(
        executionId,
        stepId,
        skillId,
        "1.0.0",
        inputSummary,
        attempt,
        duration,
        result,
        retryReason);
  }

  public void skill(
      String executionId,
      String stepId,
      String skillId,
      String skillVersion,
      String inputSummary,
      int attempt,
      long duration,
      SkillResult result,
      String retryReason) {
    String output = result == null ? "" : safe(result.summary());
    jdbc.update(
        """
        INSERT INTO skill_execution(execution_id,step_id,skill_id,skill_version,model_name,status,
          attempt,duration_ms,input_tokens,output_tokens,retry_reason,error_message,created_at)
        VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
        """,
        executionId,
        stepId,
        skillId,
        skillVersion,
        modelName,
        result != null && result.success() ? "COMPLETED" : "FAILED",
        attempt,
        duration,
        budget.estimateTokens(inputSummary),
        budget.estimateTokens(output),
        sanitize(retryReason),
        sanitize(result == null ? "empty result" : result.error()),
        LocalDateTime.now());
  }

  public void retrieval(
      String executionId,
      Long userId,
      String query,
      List<String> sources,
      int resultCount,
      long duration,
      boolean circuitOpen) {
    jdbc.update(
        """
INSERT INTO retrieval_log(execution_id,user_id,query_hash,query_summary,sources,result_count,
  hit,duration_ms,circuit_open,created_at) VALUES(?,?,?,?,?,?,?,?,?,?)
""",
        executionId,
        userId,
        hash(query),
        sanitize(query),
        String.join(",", sources),
        resultCount,
        resultCount > 0,
        duration,
        circuitOpen,
        LocalDateTime.now());
  }

  public void answer(
      String executionId,
      int evidenceCount,
      int rejectedClaims,
      String status,
      String promptContent) {
    ensurePromptVersion(promptContent);
    jdbc.update(
        """
        INSERT INTO answer_evaluation(execution_id,prompt_version,model_name,evidence_count,
          rejected_claims,status,created_at) VALUES(?,?,?,?,?,?,?)
        """,
        executionId,
        promptVersion,
        modelName,
        evidenceCount,
        rejectedClaims,
        status,
        LocalDateTime.now());
  }

  public Map<String, Object> metrics() {
    Map<String, Object> value = new LinkedHashMap<>();
    value.put("executions", one("SELECT COUNT(*) FROM agent_execution"));
    value.put(
        "failedExecutions", one("SELECT COUNT(*) FROM agent_execution WHERE status='FAILED'"));
    value.put(
        "averageSkillDurationMs", one("SELECT COALESCE(AVG(duration_ms),0) FROM skill_execution"));
    value.put("skillRetries", one("SELECT COUNT(*) FROM skill_execution WHERE attempt>1"));
    value.put("retrievalHitRate", one("SELECT COALESCE(AVG(hit),0) FROM retrieval_log"));
    value.put(
        "rejectedClaims", one("SELECT COALESCE(SUM(rejected_claims),0) FROM answer_evaluation"));
    return value;
  }

  private Number one(String sql) {
    Number n = jdbc.queryForObject(sql, Number.class);
    return n == null ? 0 : n;
  }

  private void ensurePromptVersion(String promptContent) {
    jdbc.update(
        """
        INSERT INTO prompt_version(version,prompt_name,content_hash,active,created_at)
        VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE active=VALUES(active) """,
        promptVersion,
        "bank-agent",
        hash(promptContent),
        true,
        LocalDateTime.now());
  }

  public String sanitize(String value) {
    if (value == null) return null;
    String clean = value.replaceAll("(?i)(sk-[a-z0-9_-]{8,}|bearer\\s+[a-z0-9._-]+)", "[REDACTED]");
    return clean.length() > 300 ? clean.substring(0, 300) + "…" : clean;
  }

  private String safe(String value) {
    return value == null ? "" : value;
  }

  private String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256")
                  .digest(safe(value).getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      return "hash-error";
    }
  }
}
