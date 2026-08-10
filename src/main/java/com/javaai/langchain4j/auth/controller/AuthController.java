/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.auth.controller;

import com.javaai.langchain4j.auth.dto.LoginRequest;
import com.javaai.langchain4j.auth.dto.LoginResponse;
import com.javaai.langchain4j.auth.dto.RegisterRequest;
import com.javaai.langchain4j.auth.dto.UserResponse;
import com.javaai.langchain4j.auth.service.AuthService;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.user.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@Tag(name = "用户认证", description = "用户注册、登录、身份查询与退出登录")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  /** 创建新用户账号，并返回不包含密码的用户信息。 */
  @Operation(summary = "注册用户")
  @PostMapping("/register")
  public ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
    return ApiResponse.success("注册成功", authService.register(request));
  }

  /** 校验用户名和密码，成功后签发访问令牌。 */
  @Operation(summary = "用户登录")
  @PostMapping("/login")
  public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
    return ApiResponse.success("登录成功", authService.login(request));
  }

  /** 查询当前访问令牌对应的登录用户信息。 */
  @Operation(summary = "查询当前用户")
  @GetMapping("/me")
  public ApiResponse<UserResponse> currentUser(@AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", UserResponse.from(user));
  }

  /** 结束当前客户端登录状态；客户端应同时清除本地访问令牌。 */
  @Operation(summary = "退出登录")
  @PostMapping("/logout")
  public ApiResponse<Void> logout() {
    return ApiResponse.success("退出成功", null);
  }
}
