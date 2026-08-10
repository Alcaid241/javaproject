package com.javaai.langchain4j.auth;

import com.javaai.langchain4j.auth.security.JwtService;
import com.javaai.langchain4j.user.entity.User;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceUnitTest {

    private static final String SECRET =
            "unit-test-secret-that-is-long-enough-for-hmac-sha-256-signing";

    @Test
    void tokenContainsAuthenticatedUserId() {
        JwtService jwtService = new JwtService(SECRET, 7200);
        User user = new User();
        user.setId(42L);
        user.setUsername("alice");
        user.setRole("USER");

        String token = jwtService.createToken(user);

        assertEquals(42L, jwtService.getUserId(token));
        assertEquals(7200L, jwtService.getExpirationSeconds());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService issuer = new JwtService(SECRET, 7200);
        JwtService verifier = new JwtService(
                "another-unit-test-secret-that-is-long-enough-for-hmac-signing",
                7200
        );
        User user = new User();
        user.setId(42L);
        user.setUsername("alice");
        user.setRole("USER");

        String token = issuer.createToken(user);

        assertThrows(JwtException.class, () -> verifier.getUserId(token));
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("too-short", 7200));
    }
}
