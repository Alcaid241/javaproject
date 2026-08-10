/** 文件职责：执行对应流程的规则校验、保护或决策判断。 */
package com.javaai.langchain4j.common;

import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BadCredentialsException.class)
  public ResponseEntity<ApiResponse<Void>> handleBadCredentials() {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error(401, "用户名或密码错误"));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<Void>> handleValidation(
      MethodArgumentNotValidException exception) {
    FieldError fieldError =
        exception.getBindingResult().getFieldErrors().stream().findFirst().orElse(null);
    String message = fieldError == null ? "请求参数不正确" : fieldError.getDefaultMessage();
    return ResponseEntity.badRequest().body(ApiResponse.error(400, message));
  }

  @ExceptionHandler({IllegalArgumentException.class, DuplicateKeyException.class})
  public ResponseEntity<ApiResponse<Void>> handleConflict(Exception exception) {
    String message =
        exception instanceof DuplicateKeyException
            ? "用户名或手机号已存在"
            : safeClientMessage(exception.getMessage());
    return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.error(409, message));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception exception) {
    log.error("未处理的后端异常", exception);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ApiResponse.error(500, "服务暂时不可用，请稍后重试"));
  }

  private String safeClientMessage(String message) {
    if (message == null || message.isBlank()) return "请求参数不正确";
    String lower = message.toLowerCase(Locale.ROOT);
    if (lower.contains("name for argument")
        || lower.contains("parameter name information")
        || lower.contains("via reflection")
        || lower.contains("exception")
        || lower.contains("stacktrace")) {
      log.warn("已隐藏不应返回给客户端的内部异常: {}", message);
      return "请求处理失败，请稍后重试";
    }
    return message.length() > 240 ? "请求参数不正确" : message;
  }
}
