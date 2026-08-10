/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.prompt;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PromptReleaseService {
  private final JdbcTemplate jdbc;

  public PromptReleaseService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<PromptRelease> active(String promptId) {
    return jdbc
        .query(
            "SELECT * FROM prompt_release WHERE prompt_id=? AND status='ACTIVE' LIMIT 1",
            (rs, row) -> map(rs),
            promptId)
        .stream()
        .findFirst();
  }

  public Optional<PromptRelease> find(String promptId, String version) {
    return jdbc
        .query(
            "SELECT * FROM prompt_release WHERE prompt_id=? AND version=? LIMIT 1",
            (rs, row) -> map(rs),
            promptId,
            version)
        .stream()
        .findFirst();
  }

  public List<PromptRelease> list(String promptId) {
    String sql =
        promptId == null || promptId.isBlank()
            ? "SELECT * FROM prompt_release ORDER BY created_at DESC"
            : "SELECT * FROM prompt_release WHERE prompt_id=? ORDER BY created_at DESC";
    return promptId == null || promptId.isBlank()
        ? jdbc.query(sql, (rs, row) -> map(rs))
        : jdbc.query(sql, (rs, row) -> map(rs), promptId);
  }

  public PromptRelease create(PromptReleaseRequest request, Long userId) {
    validate(request);
    LocalDateTime now = LocalDateTime.now();
    try {
      jdbc.update(
          """
          INSERT INTO prompt_release
          (prompt_id,version,content,status,change_note,created_by,created_at)
          VALUES(?,?,?,'CANDIDATE',?,?,?)
          """,
          request.promptId().trim(),
          request.version().trim(),
          request.content().trim(),
          trim(request.changeNote(), 500),
          userId,
          now);
    } catch (DuplicateKeyException duplicate) {
      throw new IllegalArgumentException("Prompt 候选版本已存在");
    }
    return find(request.promptId().trim(), request.version().trim()).orElseThrow();
  }

  @Transactional(transactionManager = "transactionManager")
  public PromptRelease activate(String promptId, String version) {
    PromptRelease target =
        find(promptId, version).orElseThrow(() -> new IllegalArgumentException("Prompt 版本不存在"));
    jdbc.update(
        "UPDATE prompt_release SET status='ARCHIVED' WHERE prompt_id=? AND status='ACTIVE'",
        promptId);
    int updated =
        jdbc.update(
            "UPDATE prompt_release SET status='ACTIVE',activated_at=? WHERE prompt_id=? AND"
                + " version=?",
            LocalDateTime.now(),
            promptId,
            version);
    if (updated != 1) throw new IllegalStateException("Prompt 版本激活失败");
    return find(target.promptId(), target.version()).orElseThrow();
  }

  @Transactional(transactionManager = "transactionManager")
  public PromptRelease rollback(String promptId, String version) {
    return activate(promptId, version);
  }

  private void validate(PromptReleaseRequest request) {
    if (request == null || request.promptId() == null || request.promptId().isBlank())
      throw new IllegalArgumentException("promptId 不能为空");
    if (request.version() == null
        || !request.version().matches("[0-9]+\\.[0-9]+\\.[0-9]+(?:[-+][A-Za-z0-9.-]+)?"))
      throw new IllegalArgumentException("版本号必须使用语义化格式，例如 2.1.0");
    if (request.content() == null || request.content().isBlank())
      throw new IllegalArgumentException("Prompt 内容不能为空");
    if (request.content().length() > 100_000) throw new IllegalArgumentException("Prompt 内容超过长度上限");
  }

  private PromptRelease map(java.sql.ResultSet rs) throws java.sql.SQLException {
    var activated = rs.getTimestamp("activated_at");
    return new PromptRelease(
        rs.getString("prompt_id"),
        rs.getString("version"),
        rs.getString("content"),
        rs.getString("status"),
        rs.getString("change_note"),
        rs.getObject("created_by", Long.class),
        rs.getTimestamp("created_at").toLocalDateTime(),
        activated == null ? null : activated.toLocalDateTime());
  }

  private String trim(String value, int max) {
    if (value == null) return null;
    return value.length() <= max ? value : value.substring(0, max);
  }
}
