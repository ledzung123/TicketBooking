package com.example.TicketBooking.integration;

import com.example.TicketBooking.config.RefreshTokenCleanup;
import com.example.TicketBooking.dto.LoginRequest;
import com.example.TicketBooking.dto.RefreshTokenRequest;
import com.example.TicketBooking.dto.RegisterRequest;
import com.example.TicketBooking.entity.Role;
import com.example.TicketBooking.repository.RefreshTokenRepository;
import com.example.TicketBooking.repository.UserRepository;
import com.example.TicketBooking.service.AuthService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIf("databaseAvailable")
@Transactional
class AuthPostgresTest extends PostgresTestSupport {
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired RefreshTokenRepository tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired RefreshTokenCleanup cleanup;
    @Autowired JdbcTemplate jdbc;

    @Test
    void registerLoginRefreshAndLogout_persistsAndRevokesSessions() {
        String email = "session@example.com";
        String password = "demo-password";
        var registered = auth.register(new RegisterRequest(email, password, "Demo", "0123456789"));
        var customer = users.findByEmail(email).orElseThrow();
        assertThat(customer.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(encoder.matches(password, customer.getPassword())).isTrue();

        var login = auth.login(new LoginRequest(email, password));
        var refreshed = auth.refresh(new RefreshTokenRequest(login.getRefreshToken()));
        tokens.flush();
        assertThat(tokens.findByToken(login.getRefreshToken())).isEmpty();
        assertThat(tokens.findByToken(refreshed.getRefreshToken())).isPresent();
        assertThat(tokens.findByToken(registered.getRefreshToken())).isPresent();

        auth.logout(new UsernamePasswordAuthenticationToken(email, null));
        tokens.flush();
        assertThat(tokens.existsByUserId(customer.getId())).isFalse();
    }

    @Test
    void cleanup_removesExpiredSessionsAndKeepsValidOnes() {
        String email = "cleanup@example.com";
        String password = "demo-password";
        String expired = auth.register(new RegisterRequest(email, password, "Demo", "0123456789"))
                .getRefreshToken();
        String valid = auth.login(new LoginRequest(email, password)).getRefreshToken();
        tokens.flush();
        expireInDatabase(expired);

        // Run the scheduled method directly instead of waiting for the next hour.
        cleanup.removeExpiredSessions();

        assertThat(tokens.findByToken(expired)).isEmpty();
        assertThat(tokens.findByToken(valid)).isPresent();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void refresh_expiredDatabaseSession_commitsDeletion() {
        String email = UUID.randomUUID() + "@example.com";
        try {
            String token = auth.register(new RegisterRequest(email, "demo-password", "Demo", "0123456789"))
                    .getRefreshToken();
            // Keep the signed JWT valid so the service reaches the stored expiry check.
            expireInDatabase(token);
            assertThatThrownBy(() -> auth.refresh(new RefreshTokenRequest(token)))
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Token is outdated");

            // The service transaction has ended, so this query checks the committed deletion.
            assertThat(tokens.findByToken(token)).isEmpty();
        } finally {
            jdbc.update("delete from refresh_token where user_id in (select id from users where email=?)", email);
            jdbc.update("delete from users where email=?", email);
        }
    }

    private void expireInDatabase(String token) {
        assertThat(jdbc.update("""
                update refresh_token set expiry_date = now() - interval '1 day' where token = ?
                """, token)).isOne();
    }
}
