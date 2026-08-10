package com.javaai.langchain4j.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javaai.langchain4j.auth.security.JsonAccessDeniedHandler;
import com.javaai.langchain4j.auth.security.JsonAuthenticationEntryPoint;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityResponseUnitTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void unauthenticatedRequestReturnsJson401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        JsonAuthenticationEntryPoint entryPoint = new JsonAuthenticationEntryPoint(objectMapper);

        entryPoint.commence(
                new MockHttpServletRequest(),
                response,
                new BadCredentialsException("invalid")
        );

        assertEquals(401, response.getStatus());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        assertTrue(response.getContentAsString().contains("\"code\":401"));
        assertTrue(response.getContentAsString().contains("未登录"));
    }

    @Test
    void forbiddenRequestReturnsJson403() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        JsonAccessDeniedHandler deniedHandler = new JsonAccessDeniedHandler(objectMapper);

        deniedHandler.handle(
                new MockHttpServletRequest(),
                response,
                new AccessDeniedException("forbidden")
        );

        assertEquals(403, response.getStatus());
        assertEquals("application/json;charset=UTF-8", response.getContentType());
        assertTrue(response.getContentAsString().contains("\"code\":403"));
        assertTrue(response.getContentAsString().contains("没有权限"));
    }
}
