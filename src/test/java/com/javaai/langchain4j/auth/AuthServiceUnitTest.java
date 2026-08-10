package com.javaai.langchain4j.auth;

import com.javaai.langchain4j.auth.dto.LoginRequest;
import com.javaai.langchain4j.auth.dto.LoginResponse;
import com.javaai.langchain4j.auth.dto.RegisterRequest;
import com.javaai.langchain4j.auth.dto.UserResponse;
import com.javaai.langchain4j.auth.security.JwtService;
import com.javaai.langchain4j.auth.service.AuthService;
import com.javaai.langchain4j.user.entity.User;
import com.javaai.langchain4j.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceUnitTest {

    private UserService userService;
    private JwtService jwtService;
    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        jwtService = mock(JwtService.class);
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new AuthService(userService, passwordEncoder, jwtService);
    }

    @Test
    void registerEncryptsPasswordAndCreatesNormalUser() {
        when(userService.usernameExists("alice")).thenReturn(false);
        when(userService.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1L);
            return user;
        });

        UserResponse response = authService.register(
                new RegisterRequest(" alice ", "Example123!", "Alice")
        );

        assertEquals(1L, response.id());
        assertEquals("alice", response.username());
        assertEquals("USER", response.role());
        verify(userService).save(org.mockito.ArgumentMatchers.argThat(user ->
                !user.getPasswordHash().equals("Example123!")
                        && passwordEncoder.matches("Example123!", user.getPasswordHash())
                        && Integer.valueOf(1).equals(user.getStatus())
        ));
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(userService.usernameExists("alice")).thenReturn(true);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> authService.register(new RegisterRequest("alice", "Example123!", "Alice"))
        );

        assertEquals("用户名已存在", exception.getMessage());
        verify(userService, never()).save(any());
    }

    @Test
    void loginReturnsSignedTokenForValidPassword() {
        User user = activeUser("alice", "Example123!");
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));
        when(jwtService.createToken(user)).thenReturn("signed.jwt.token");
        when(jwtService.getExpirationSeconds()).thenReturn(7200L);

        LoginResponse response = authService.login(new LoginRequest("alice", "Example123!"));

        assertEquals("signed.jwt.token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(7200L, response.expiresIn());
        assertEquals(1L, response.user().id());
    }

    @Test
    void loginDoesNotRevealWhetherUsernameOrPasswordWasWrong() {
        User user = activeUser("alice", "Example123!");
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));
        when(userService.findByUsername("missing")).thenReturn(Optional.empty());

        BadCredentialsException wrongPassword = assertThrows(
                BadCredentialsException.class,
                () -> authService.login(new LoginRequest("alice", "wrong-password"))
        );
        BadCredentialsException missingUser = assertThrows(
                BadCredentialsException.class,
                () -> authService.login(new LoginRequest("missing", "wrong-password"))
        );

        assertEquals("用户名或密码错误", wrongPassword.getMessage());
        assertEquals(wrongPassword.getMessage(), missingUser.getMessage());
    }

    @Test
    void disabledUserCannotLogin() {
        User user = activeUser("alice", "Example123!");
        user.setStatus(0);
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));

        assertThrows(
                BadCredentialsException.class,
                () -> authService.login(new LoginRequest("alice", "Example123!"))
        );
    }

    private User activeUser(String username, String rawPassword) {
        User user = new User();
        user.setId(1L);
        user.setUsername(username);
        user.setNickname("Alice");
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole("USER");
        user.setStatus(1);
        assertNotEquals(rawPassword, user.getPasswordHash());
        assertTrue(passwordEncoder.matches(rawPassword, user.getPasswordHash()));
        return user;
    }
}
