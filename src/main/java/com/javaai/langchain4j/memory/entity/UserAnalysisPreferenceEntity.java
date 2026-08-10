/** 文件职责：定义关系数据库持久化实体及字段映射。 */
package com.javaai.langchain4j.memory.entity;

import com.baomidou.mybatisplus.annotation.*;
import java.time.LocalDateTime;

@TableName("user_analysis_preference")
public class UserAnalysisPreferenceEntity {
  @TableId("user_id")
  private Long userId;

  @TableField("preferred_banks")
  private String preferredBanks;

  @TableField("preferred_metrics")
  private String preferredMetrics;

  @TableField("preferred_output_format")
  private String preferredOutputFormat;

  @TableField("analysis_depth")
  private String analysisDepth;

  @TableField("personalization_enabled")
  private Boolean personalizationEnabled;

  @TableField("updated_at")
  private LocalDateTime updatedAt;

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long v) {
    userId = v;
  }

  public String getPreferredBanks() {
    return preferredBanks;
  }

  public void setPreferredBanks(String v) {
    preferredBanks = v;
  }

  public String getPreferredMetrics() {
    return preferredMetrics;
  }

  public void setPreferredMetrics(String v) {
    preferredMetrics = v;
  }

  public String getPreferredOutputFormat() {
    return preferredOutputFormat;
  }

  public void setPreferredOutputFormat(String v) {
    preferredOutputFormat = v;
  }

  public String getAnalysisDepth() {
    return analysisDepth;
  }

  public void setAnalysisDepth(String v) {
    analysisDepth = v;
  }

  public Boolean getPersonalizationEnabled() {
    return personalizationEnabled;
  }

  public void setPersonalizationEnabled(Boolean v) {
    personalizationEnabled = v;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime v) {
    updatedAt = v;
  }
}
