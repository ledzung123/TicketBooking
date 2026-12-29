package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.*;
import com.example.TicketBooking.entity.RefreshToken;
import com.example.TicketBooking.entity.Role;
import com.example.TicketBooking.entity.User;
import com.example.TicketBooking.exception.DuplicateResourceException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.repository.RefreshTokenRepository;
import com.example.TicketBooking.repository.UserRepository;
import com.example.TicketBooking.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    private static final String EMAIL = "reader@example.com";
    private static final String PASSWORD = "test-password";
    private static final long REFRESH_TTL_MS = 604_800_000L;
    private final RefreshTokenRequest request = new RefreshTokenRequest("old-refresh");

    @Mock UserRepository users;
    @Mock RefreshTokenRepository tokens;
    @Mock PasswordEncoder encoder;
    @Mock AuthenticationManager manager;
    @Mock JwtTokenProvider jwt;
    @InjectMocks AuthService service;

    @Test
    void register_duplicateEmail_stopsBeforeEncoding() {
        when(users.existsByEmail(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> service.register(registration()))
                .isInstanceOf(DuplicateResourceException.class).hasMessage("Email already exists");

        verify(users, never()).save(any());
        verifyNoInteractions(encoder, jwt, tokens);
    }

    @Test
    void register_valid_encodesPasswordAndSavesCustomer() {
        RegisterRequest input = registration();
        when(users.existsByEmail(EMAIL)).thenReturn(false);
        when(encoder.encode(PASSWORD)).thenReturn("encoded-password");
        stubNewTokens();

        AuthResponse response = service.register(input);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(users).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertThat(saved.getEmail()).isEqualTo(EMAIL);
        assertThat(saved.getFullName()).isEqualTo(input.getFullName());
        assertThat(saved.getPhone()).isEqualTo(input.getPhone());
        assertThat(saved.getPassword()).isEqualTo("encoded-password").isNotEqualTo(PASSWORD);
        assertThat(saved.getRole()).isEqualTo(Role.CUSTOMER);
        verify(encoder).encode(PASSWORD);
        verify(tokens).save(argThat(token -> token.getUser() == saved));
        assertNewPair(response, saved);
    }

    @Test
    void login_badCredentials_doesNotIssueTokens() {
        when(manager.authenticate(any())).thenThrow(new BadCredentialsException("Rejected"));

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, PASSWORD)))
                .isInstanceOf(BadCredentialsException.class).hasMessage("Wrong email or password");

        verifyNoInteractions(users, jwt, tokens);
    }

    @Test
    void login_missingUserAfterAuthentication_doesNotIssueTokens() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest(EMAIL, PASSWORD)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("User not found");

        verify(manager).authenticate(any());
        verifyNoInteractions(jwt, tokens);
    }

    @Test
    void login_valid_authenticatesAndStoresRefreshToken() {
        User owner = customer();
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        stubNewTokens();

        Instant before = Instant.now();
        AuthResponse response = service.login(new LoginRequest(EMAIL, PASSWORD));
        Instant after = Instant.now();

        ArgumentCaptor<Authentication> credentials = ArgumentCaptor.forClass(Authentication.class);
        ArgumentCaptor<RefreshToken> stored = ArgumentCaptor.forClass(RefreshToken.class);
        InOrder order = inOrder(manager, users, tokens);
        order.verify(manager).authenticate(credentials.capture());
        order.verify(users).findByEmail(EMAIL);
        order.verify(tokens).save(stored.capture());

        assertThat(credentials.getValue().getName()).isEqualTo(EMAIL);
        assertThat(credentials.getValue().getCredentials()).isEqualTo(PASSWORD);
        assertThat(credentials.getValue().isAuthenticated()).isFalse();
        assertThat(stored.getValue().getUser()).isSameAs(owner);
        assertThat(stored.getValue().getId()).isEqualTo("new-id");
        assertThat(stored.getValue().getToken()).isEqualTo(response.getRefreshToken());
        // The database stores an absolute refresh expiry. The response reports access lifetime in seconds.
        assertThat(stored.getValue().getExpiryDate())
                .isBetween(before.plusMillis(REFRESH_TTL_MS), after.plusMillis(REFRESH_TTL_MS));
        assertNewPair(response, owner);
    }

    @Test
    void refresh_expiredJwt_rejectsBeforeDatabaseLookup() {
        when(jwt.parseRefreshToken("old-refresh")).thenThrow(ExpiredJwtException.class);
        assertRejectedRefresh("Token is outdated");
        verifyNoInteractions(tokens, users);
    }

    @Test
    void refresh_invalidJwt_rejectsBeforeDatabaseLookup() {
        when(jwt.parseRefreshToken("old-refresh")).thenThrow(new JwtException("Invalid"));
        assertRejectedRefresh("Invalid token");
        verifyNoInteractions(tokens, users);
    }

    @Test
    void refresh_emptyToken_rejectsBeforeDatabaseLookup() {
        when(jwt.parseRefreshToken("")).thenThrow(new IllegalArgumentException());
        assertThatThrownBy(() -> service.refresh(new RefreshTokenRequest("")))
                .isInstanceOf(BadCredentialsException.class).hasMessage("Invalid token");
        verifyNoInteractions(tokens, users);
    }

    @Test
    void refresh_revokedToken_doesNotIssueNewTokens() {
        stubOldClaims();
        when(tokens.findById("old-id")).thenReturn(Optional.empty());
        assertRejectedRefresh("Token has been recalled");
        verifyNoInteractions(users);
        verify(tokens, never()).save(any());
    }

    @Test
    void refresh_expiredDatabaseRecord_rejectsAndRequestsDeletion() {
        RefreshToken expired = stubStoredToken(Instant.now().minusSeconds(60));

        assertRejectedRefresh("Token is outdated");

        // Mockito verifies the delete request only. Transaction rollback requires a database test.
        verify(tokens).delete(same(expired));
        verify(tokens, never()).save(any());
        verifyNoInteractions(users);
    }

    @Test
    void refresh_missingUser_doesNotRotate() {
        stubStoredToken(Instant.now().plusSeconds(600));
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());
        assertRejectedRefresh("User does not exists");
        verify(tokens, never()).delete(any());
        verify(tokens, never()).save(any());
    }

    @Test
    void refresh_valid_rotatesToken() {
        User owner = customer();
        RefreshToken previous = stubStoredToken(Instant.now().plusSeconds(600));
        previous.setUser(owner);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        stubNewTokens();

        AuthResponse response = service.refresh(request);

        ArgumentCaptor<RefreshToken> replacement = ArgumentCaptor.forClass(RefreshToken.class);
        InOrder order = inOrder(tokens);
        order.verify(tokens).findById("old-id");
        order.verify(tokens).delete(same(previous));
        order.verify(tokens).save(replacement.capture());

        RefreshToken saved = replacement.getValue();
        assertThat(saved.getId()).isEqualTo("new-id");
        assertThat(saved.getToken()).isEqualTo(response.getRefreshToken())
                .isNotEqualTo(request.getRefreshToken());
        assertThat(saved.getUser()).isSameAs(owner);
        assertNewPair(response, owner);
    }

    @Test
    void logout_missingUser_doesNotDeleteTokens() {
        var principal = mock(Authentication.class);
        when(principal.getName()).thenReturn(EMAIL);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.logout(principal)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(tokens);
    }

    @Test
    void logout_valid_revokesTokensForCurrentUser() {
        var principal = mock(Authentication.class);
        when(principal.getName()).thenReturn(EMAIL);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(customer()));

        service.logout(principal);

        verify(tokens).deleteByUserId(7L);
    }

    private void stubNewTokens() {
        Claims claims = mock(Claims.class);
        when(jwt.generateAccessToken(any(User.class))).thenReturn("new-access");
        when(jwt.generateRefreshToken(any(User.class))).thenReturn("new-refresh");
        when(jwt.parseRefreshToken("new-refresh")).thenReturn(claims);
        when(claims.getId()).thenReturn("new-id");
        when(jwt.getAccessExpirationMs()).thenReturn(900_000L);
        when(jwt.getRefreshExpirationMs()).thenReturn(REFRESH_TTL_MS);
    }

    private void assertNewPair(AuthResponse response, User owner) {
        verify(jwt).generateAccessToken(same(owner));
        verify(jwt).generateRefreshToken(same(owner));
        assertThat(response.getAccessToken()).isEqualTo("new-access");
        assertThat(response.getRefreshToken()).isEqualTo("new-refresh");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(900L);
    }

    private void assertRejectedRefresh(String message) {
        assertThatThrownBy(() -> service.refresh(request))
                .isInstanceOf(BadCredentialsException.class).hasMessage(message);
        verify(jwt, never()).generateAccessToken(any());
        verify(jwt, never()).generateRefreshToken(any());
    }

    private RegisterRequest registration() {
        return new RegisterRequest(EMAIL, PASSWORD, "Demo User", "0123456789");
    }

    private User customer() {
        User user = new User();
        user.setId(7L);
        user.setEmail(EMAIL);
        user.setRole(Role.CUSTOMER);
        return user;
    }

    private void stubOldClaims() {
        Claims claims = mock(Claims.class);
        when(jwt.parseRefreshToken("old-refresh")).thenReturn(claims);
        when(claims.getSubject()).thenReturn(EMAIL);
        when(claims.getId()).thenReturn("old-id");
    }

    private RefreshToken stubStoredToken(Instant expiry) {
        stubOldClaims();
        RefreshToken token = new RefreshToken();
        token.setId("old-id");
        token.setToken("old-refresh");
        token.setExpiryDate(expiry);
        when(tokens.findById("old-id")).thenReturn(Optional.of(token));
        return token;
    }
}
