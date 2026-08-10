package com.javaai.langchain4j.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.auth.security.JsonAuthenticationEntryPoint;
import com.javaai.langchain4j.auth.security.JwtAuthenticationFilter;
import com.javaai.langchain4j.auth.security.JwtService;
import com.javaai.langchain4j.user.entity.User;
import com.javaai.langchain4j.user.service.UserService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterUnitTest {

    private JwtService jwtService;
    private UserService userService;
    private JwtAuthenticationFilter filter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        jwtService = mock(JwtService.class);
        userService = mock(UserService.class);
        filterChain = mock(FilterChain.class);
        filter = new JwtAuthenticationFilter(
                jwtService,
                userService,
                new JsonAuthenticationEntryPoint(new ObjectMapper())
        );
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requestWithoutTokenContinuesAsAnonymous() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void validTokenCreatesAuthenticatedUser() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer valid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        User user = activeUser();
        when(jwtService.getUserId("valid-token")).thenReturn(1L);
        when(userService.findById(1L)).thenReturn(Optional.of(user));

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertTrue(SecurityContextHolder.getContext().getAuthentication().isAuthenticated());
        assertSame(user, SecurityContextHolder.getContext().getAuthentication().getPrincipal());
        assertEquals(
                "ROLE_USER",
                SecurityContextHolder.getContext().getAuthentication().getAuthorities().iterator().next().getAuthority()
        );
    }

    @Test
    void invalidTokenReturns401AndDoesNotContinue() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer invalid-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(jwtService.getUserId("invalid-token")).thenThrow(new IllegalArgumentException("invalid"));

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":401"));
        verify(filterChain, never()).doFilter(request, response);
    }

    private User activeUser() {
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setRole("USER");
        user.setStatus(1);
        return user;
    }
}
