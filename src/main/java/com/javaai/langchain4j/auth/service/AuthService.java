/** 文件职责：封装对应领域的业务流程，并协调下层组件完成处理。 */
package com.javaai.langchain4j.auth.service;

import com.javaai.langchain4j.auth.dto.LoginRequest;
import com.javaai.langchain4j.auth.dto.LoginResponse;
import com.javaai.langchain4j.auth.dto.RegisterRequest;
import com.javaai.langchain4j.auth.dto.UserResponse;
import com.javaai.langchain4j.auth.security.JwtService;
import com.javaai.langchain4j.user.entity.User;
import com.javaai.langchain4j.user.service.UserService;
import java.time.LocalDateTime;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private final UserService userService;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;

  public AuthService(
      UserService userService, PasswordEncoder passwordEncoder, JwtService jwtService) {
    this.userService = userService;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
  }

  @Transactional(transactionManager = "transactionManager")
  public UserResponse register(RegisterRequest request) {
    String username = request.username().trim();
    if (userService.usernameExists(username)) {
      throw new IllegalArgumentException("用户名已存在");
    }

    LocalDateTime now = LocalDateTime.now();
    User user = new User();
    user.setUsername(username);
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setNickname(normalizeNickname(request.nickname(), username));
    user.setRole("USER");
    user.setStatus(1);
    user.setCreatedAt(now);
    user.setUpdatedAt(now);
    return UserResponse.from(userService.save(user));
  }

  public LoginResponse login(LoginRequest request) {
    User user =
        userService
            .findByUsername(request.username().trim())
            .filter(candidate -> Integer.valueOf(1).equals(candidate.getStatus()))
            .orElseThrow(() -> new BadCredentialsException("用户名或密码错误"));

    if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw new BadCredentialsException("用户名或密码错误");
    }

    return new LoginResponse(
        jwtService.createToken(user),
        "Bearer",
        jwtService.getExpirationSeconds(),
        UserResponse.from(user));
  }

  private String normalizeNickname(String nickname, String username) {
    return nickname == null || nickname.isBlank() ? username : nickname.trim();
  }
}
