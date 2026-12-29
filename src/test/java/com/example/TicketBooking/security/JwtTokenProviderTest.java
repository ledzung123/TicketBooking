package com.example.TicketBooking.security;

import com.example.TicketBooking.entity.Role;
import com.example.TicketBooking.entity.User;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class JwtTokenProviderTest {
    private final JwtTokenProvider provider = new JwtTokenProvider();
    private final User user = new User();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(provider, "secret", UUID.randomUUID().toString());
        ReflectionTestUtils.setField(provider, "accessExpirationMs", 60000L);
        ReflectionTestUtils.setField(provider, "refreshExpirationMs", 120000L);
        user.setEmail("customer@example.com");
        user.setRole(Role.CUSTOMER);
    }

    @Test
    void accessToken_onlyAuthenticatesApiRequests() {
        String token = provider.generateAccessToken(user);
        assertThat(provider.extractAccessEmail(token)).isEqualTo(user.getEmail());
        assertThatThrownBy(() -> provider.parseRefreshToken(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void refreshToken_onlyRefreshesSession() {
        String token = provider.generateRefreshToken(user);
        var claims = provider.parseRefreshToken(token);
        assertThat(claims.getSubject()).isEqualTo(user.getEmail());
        assertThat(claims.getId()).isNotBlank();
        assertThatThrownBy(() -> provider.extractAccessEmail(token)).isInstanceOf(JwtException.class);
    }
}
