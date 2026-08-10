/** 文件职责：提供对应业务能力的 HTTP 接口，并负责请求参数与响应模型的转换。 */
package com.javaai.langchain4j.auth.controller;

import com.javaai.langchain4j.auth.dto.LoginRequest;
import com.javaai.langchain4j.auth.dto.LoginResponse;
import com.javaai.langchain4j.auth.dto.RegisterRequest;
import com.javaai.langchain4j.auth.dto.UserResponse;
import com.javaai.langchain4j.auth.service.AuthService;
import com.javaai.langchain4j.common.ApiResponse;
import com.javaai.langchain4j.user.entity.User;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/register")
  public ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
    return ApiResponse.success("注册成功", authService.register(request));
  }

  @PostMapping("/login")
  public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
    return ApiResponse.success("登录成功", authService.login(request));
  }

  @GetMapping("/me")
  public ApiResponse<UserResponse> currentUser(@AuthenticationPrincipal User user) {
    return ApiResponse.success("获取成功", UserResponse.from(user));
  }

  @PostMapping("/logout")
  public ApiResponse<Void> logout() {
    return ApiResponse.success("退出成功", null);
  }
}
