/** 文件职责：保存待确认候选，并处理用户明确确认后的图谱写入。 */
package com.javaai.langchain4j.knowledge.service;

import com.javaai.langchain4j.agent.orchestrator.AgentExecutionResult;
import com.javaai.langchain4j.knowledge.model.PendingMetricCandidate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class MetricCandidateConfirmationService {
  private static final String CONFIRM_KEYWORD = "确认加入";
  private static final Pattern CANDIDATE_NUMBER =
      Pattern.compile("[0-9]+|[零〇一二两三四五六七八九十百]+");

  private final MetricCandidateResponseService responseService;
  private final PendingMetricCandidateStore store;
  private final MetricGraphCompletionService graphCompletionService;

  public MetricCandidateConfirmationService(
      MetricCandidateResponseService responseService,
      PendingMetricCandidateStore store,
      MetricGraphCompletionService graphCompletionService) {
    this.responseService = responseService;
    this.store = store;
    this.graphCompletionService = graphCompletionService;
  }

  public void remember(
      Long userId, Long conversationId, AgentExecutionResult executionResult) {
    List<PendingMetricCandidate> candidates =
        responseService.candidates(executionResult).stream().map(this::candidate).toList();
    if (!candidates.isEmpty()) store.save(userId, conversationId, candidates);
  }

  public boolean isConfirmationRequest(String message) {
    String input = message == null ? "" : message;
    return isDecline(input) || input.contains(CONFIRM_KEYWORD);
  }

  /** 空 Optional 表示当前消息不是确认指令，应继续走正常问答链路。 */
  public Optional<String> confirmIfRequested(
      Long userId, Long conversationId, String message) {
    String input = message == null ? "" : message;
    boolean declined = isDecline(input);
    int keywordIndex = input.indexOf(CONFIRM_KEYWORD);
    if (!declined && keywordIndex < 0) return Optional.empty();

    List<PendingMetricCandidate> pending = store.find(userId, conversationId);
    if (pending.isEmpty()) {
      return Optional.of("当前会话没有等待确认的指标候选，请先查询需要补全的指标。");
    }
    if (declined) {
      store.clear(userId, conversationId);
      return Optional.of("已取消写入，本次候选不会加入知识图谱。");
    }

    String suffix = input.substring(keywordIndex + CONFIRM_KEYWORD.length());
    boolean all = suffix.contains("全部") || suffix.contains("所有");
    List<Integer> indexes = new ArrayList<>();
    if (all) {
      for (int index = 0; index < pending.size(); index++) indexes.add(index);
    } else {
      LinkedHashSet<Integer> unique = new LinkedHashSet<>();
      Matcher numbers = CANDIDATE_NUMBER.matcher(suffix);
      while (numbers.find()) unique.add(candidateNumber(numbers.group()));
      if (unique.isEmpty()) {
        return Optional.of("未识别到候选序号，请回复例如“确认加入第1、2、3项”或“确认加入第一、二、三项”。");
      }
      for (int requested : unique) {
        if (requested < 1 || requested > pending.size()) {
          return Optional.of(
              "候选序号无效，当前共有 "
                  + pending.size()
                  + " 项，请回复例如“确认加入第1、2、3项”；如需拒绝，请回复“不写入”或“不加入”。");
        }
        indexes.add(requested - 1);
      }
    }

    List<PendingMetricCandidate> selected = indexes.stream().map(pending::get).toList();
    MetricGraphCompletionService.CompletionResult result =
        graphCompletionService.completeConfirmedByUser(
            userId, selected.stream().map(PendingMetricCandidate::recalledValue).toList());
    if (result.written() != selected.size()) {
      return Optional.of(
          "图谱写入未完成：成功 "
              + result.written()
              + " 项，跳过 "
              + result.skipped()
              + " 项。候选已保留，请检查数据后重试。");
    }
    store.remove(userId, conversationId, indexes);
    return Optional.of(
        "知识图谱已更新：已加入 "
            + selected.size()
            + " 项指标（"
            + String.join("、", selected.stream().map(PendingMetricCandidate::metricName).toList())
            + "）。");
  }

  private boolean isDecline(String input) {
    return input.contains("不写入") || input.contains("不加入");
  }

  private int candidateNumber(String value) {
    if (value.chars().allMatch(Character::isDigit)) return Integer.parseInt(value);
    String normalized = value.replace('〇', '零').replace('两', '二');
    if (!normalized.contains("十") && !normalized.contains("百")) {
      int result = 0;
      for (int index = 0; index < normalized.length(); index++) {
        result = result * 10 + chineseDigit(normalized.charAt(index));
      }
      return result;
    }
    int result = 0;
    int digit = 0;
    for (int index = 0; index < normalized.length(); index++) {
      char current = normalized.charAt(index);
      if (current == '百') {
        result += (digit == 0 ? 1 : digit) * 100;
        digit = 0;
      } else if (current == '十') {
        result += (digit == 0 ? 1 : digit) * 10;
        digit = 0;
      } else {
        digit = chineseDigit(current);
      }
    }
    return result + digit;
  }

  private int chineseDigit(char value) {
    return "零一二三四五六七八九".indexOf(value);
  }

  private PendingMetricCandidate candidate(Map<String, Object> value) {
    return new PendingMetricCandidate(
        string(value, "candidateId"),
        string(value, "bank"),
        integer(value.get("year")),
        string(value, "metricCode"),
        string(value, "metricName"),
        string(value, "rawValue"),
        number(value.get("numericValue")),
        string(value, "unit"),
        string(value, "scope"),
        string(value, "evidence"),
        string(value, "source"),
        string(value, "documentName"),
        number(value.get("confidence")) == null ? 0 : number(value.get("confidence")),
        string(value, "reason"));
  }

  private String string(Map<String, Object> value, String key) {
    Object raw = value.get(key);
    return raw == null ? "" : raw.toString();
  }

  private Integer integer(Object value) {
    if (value instanceof Number number) return number.intValue();
    try {
      return value == null ? null : Integer.valueOf(value.toString());
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  private Double number(Object value) {
    if (value instanceof Number number) return number.doubleValue();
    try {
      return value == null ? null : Double.valueOf(value.toString());
    } catch (NumberFormatException ignored) {
      return null;
    }
  }
}
