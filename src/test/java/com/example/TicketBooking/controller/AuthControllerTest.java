package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.*;
import com.example.TicketBooking.exception.DuplicateResourceException;
import com.example.TicketBooking.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import(MvcSecurityConfig.class)
class AuthControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private static final String BASE = "/api/v1/auth";
    private static final String LOGIN = """
            {"email":"reader@example.com","password":"test-password"}
            """;
    private static final String REGISTER = """
            {"email":"reader@example.com","password":"test-password","fullName":"Demo User"}
            """;

    @Test
    void register_valid_returns201() throws Exception {
        when(authService.register(any())).thenReturn(new AuthResponse("access", "refresh", "Bearer", 900));
        mockMvc.perform(post(BASE + "/register").contentType(APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(jsonPath("$.refreshToken").value("refresh"));
    }

    @Test
    void register_duplicate_returns409() throws Exception {
        when(authService.register(any())).thenThrow(new DuplicateResourceException("Email already exists"));
        mockMvc.perform(post(BASE + "/register").contentType(APPLICATION_JSON).content(REGISTER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void register_shortPassword_returns400() throws Exception {
        mockMvc.perform(post(BASE + "/register").contentType(APPLICATION_JSON)
                        .content(REGISTER.replace("test-password", "abc")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
        verifyNoInteractions(authService);
    }

    @Test
    void login_invalidCredentials_returns401() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("Wrong email or password"));
        mockMvc.perform(post(BASE + "/login").contentType(APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("BAD_CREDENTIALS"));
    }

    @Test
    void login_valid_returnsTokenLifetime() throws Exception {
        when(authService.login(any())).thenReturn(new AuthResponse("access", "refresh", "Bearer", 900));
        mockMvc.perform(post(BASE + "/login").contentType(APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));
    }

    @Test
    void refresh_valid_returnsNewPair() throws Exception {
        when(authService.refresh(argThat(r -> "old".equals(r.getRefreshToken()))))
                .thenReturn(new AuthResponse("new-access", "new-refresh", "Bearer", 900));
        mockMvc.perform(post(BASE + "/refresh").contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"))
                .andExpect(jsonPath("$.accessToken").value("new-access"));
    }

    @Test
    @WithMockUser(username = "reader@example.com", roles = "CUSTOMER")
    void logout_authenticated_returns204() throws Exception {
        mockMvc.perform(post(BASE + "/logout"))
                .andExpect(status().isNoContent());
        verify(authService).logout(argThat(a -> "reader@example.com".equals(a.getName())));
    }
}
