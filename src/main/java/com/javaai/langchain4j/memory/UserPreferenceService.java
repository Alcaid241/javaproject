/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.memory.dto.PreferenceUpdateRequest;
import com.javaai.langchain4j.memory.entity.UserAnalysisPreferenceEntity;
import com.javaai.langchain4j.memory.mapper.UserAnalysisPreferenceMapper;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class UserPreferenceService {
  private static final Set<String> FORMATS =
      Set.of(
          "DEFAULT",
          "TEXT",
          "TABLE",
          "TABLE_AND_ANALYSIS",
          "RISK_BRIEF",
          "REPORT",
          "PPT_OUTLINE",
          "JSON");
  private static final Set<String> DEPTHS = Set.of("BRIEF", "STANDARD", "DEEP");
  private final UserAnalysisPreferenceMapper mapper;
  private final ObjectMapper objectMapper;

  public UserPreferenceService(UserAnalysisPreferenceMapper mapper, ObjectMapper objectMapper) {
    this.mapper = mapper;
    this.objectMapper = objectMapper;
  }

  public Optional<UserAnalysisPreference> find(Long userId) {
    return Optional.ofNullable(mapper.selectById(userId)).map(this::toModel);
  }

  public UserAnalysisPreference update(Long userId, PreferenceUpdateRequest request) {
    String format = normalize(request.preferredOutputFormat(), "DEFAULT", FORMATS);
    String depth = normalize(request.analysisDepth(), "STANDARD", DEPTHS);
    UserAnalysisPreferenceEntity entity = mapper.selectById(userId);
    if (entity == null) {
      entity = new UserAnalysisPreferenceEntity();
      entity.setUserId(userId);
    }
    entity.setPreferredBanks(json(clean(request.preferredBanks(), 10)));
    entity.setPreferredMetrics(json(clean(request.preferredMetrics(), 20)));
    entity.setPreferredOutputFormat(format);
    entity.setAnalysisDepth(depth);
    if (entity.getPersonalizationEnabled() == null) entity.setPersonalizationEnabled(true);
    entity.setUpdatedAt(LocalDateTime.now());
    if (mapper.selectById(userId) == null) mapper.insert(entity);
    else mapper.updateById(entity);
    return toModel(entity);
  }

  public UserAnalysisPreference setEnabled(Long userId, boolean enabled) {
    UserAnalysisPreferenceEntity entity = mapper.selectById(userId);
    if (entity == null) entity = empty(userId);
    entity.setPersonalizationEnabled(enabled);
    entity.setUpdatedAt(LocalDateTime.now());
    if (mapper.selectById(userId) == null) mapper.insert(entity);
    else mapper.updateById(entity);
    return toModel(entity);
  }

  public void delete(Long userId) {
    mapper.deleteById(userId);
  }

  public UserAnalysisPreference applyInferred(Long userId, String category, String value) {
    UserAnalysisPreference current =
        find(userId)
            .orElse(
                new UserAnalysisPreference(
                    userId, List.of(), List.of(), "DEFAULT", "STANDARD", true, null));
    List<String> banks = new ArrayList<>(current.preferredBanks());
    List<String> metrics = new ArrayList<>(current.preferredMetrics());
    String format = current.preferredOutputFormat();
    if ("BANK".equals(category)) banks.add(value);
    else if ("METRIC".equals(category)) metrics.add(value);
    else if ("OUTPUT_FORMAT".equals(category)) format = value;
    else throw new IllegalArgumentException("不支持的画像候选类型：" + category);
    return update(
        userId, new PreferenceUpdateRequest(banks, metrics, format, current.analysisDepth()));
  }

  public String promptContext(Long userId) {
    UserAnalysisPreference p = find(userId).orElse(null);
    if (p == null || !p.personalizationEnabled()) return "个性化偏好未启用。";
    return "用户显式偏好：常用银行="
        + p.preferredBanks()
        + "；常用指标="
        + p.preferredMetrics()
        + "；输出格式="
        + p.preferredOutputFormat()
        + "；分析深度="
        + p.analysisDepth()
        + "。偏好不能覆盖本轮明确要求，也不能作为业务事实。";
  }

  private UserAnalysisPreferenceEntity empty(Long id) {
    UserAnalysisPreferenceEntity e = new UserAnalysisPreferenceEntity();
    e.setUserId(id);
    e.setPreferredBanks("[]");
    e.setPreferredMetrics("[]");
    e.setPreferredOutputFormat("DEFAULT");
    e.setAnalysisDepth("STANDARD");
    return e;
  }

  private UserAnalysisPreference toModel(UserAnalysisPreferenceEntity e) {
    return new UserAnalysisPreference(
        e.getUserId(),
        list(e.getPreferredBanks()),
        list(e.getPreferredMetrics()),
        e.getPreferredOutputFormat(),
        e.getAnalysisDepth(),
        Boolean.TRUE.equals(e.getPersonalizationEnabled()),
        e.getUpdatedAt());
  }

  private List<String> clean(List<String> values, int limit) {
    if (values == null) return List.of();
    return values.stream()
        .filter(Objects::nonNull)
        .map(String::trim)
        .filter(v -> !v.isBlank())
        .distinct()
        .limit(limit)
        .toList();
  }

  private String normalize(String value, String fallback, Set<String> allowed) {
    String normalized = value == null ? fallback : value.trim().toUpperCase(Locale.ROOT);
    if (!allowed.contains(normalized)) throw new IllegalArgumentException("不支持的偏好值：" + value);
    return normalized;
  }

  private String json(Object value) {
    try {
      return objectMapper.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private List<String> list(String json) {
    try {
      return json == null ? List.of() : objectMapper.readValue(json, new TypeReference<>() {});
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }
}
