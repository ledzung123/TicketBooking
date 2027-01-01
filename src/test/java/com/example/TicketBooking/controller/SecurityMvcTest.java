package com.example.TicketBooking.controller;

import com.example.TicketBooking.config.SecurityConfig;
import com.example.TicketBooking.entity.Role;
import com.example.TicketBooking.entity.User;
import com.example.TicketBooking.repository.UserRepository;
import com.example.TicketBooking.security.*;
import com.example.TicketBooking.service.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = {
        "jwt.secret=only-for-isolated-mvc-tests-never-use-in-production",
        "jwt.access-expiration-ms=60000", "jwt.refresh-expiration-ms=120000"
})
@Import({SecurityConfig.class, JwtTokenProvider.class, CustomUserDetailsService.class,
        JwtAccessDeniedHandler.class, JwtAuthenticationEntryPoint.class})
class SecurityMvcTest {
    private static final String PAGES = "https://ledzung123.github.io";

    @Test
    void landingPage_canPreflightHealthWithoutCredentials() throws Exception {
        mockMvc.perform(options("/actuator/health").header("Origin", PAGES)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", PAGES))
                .andExpect(header().string("Access-Control-Allow-Methods", "GET"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
    }

    @Test
    void landingPage_cannotReadCatalogOrPostHealth() throws Exception {
        mockMvc.perform(get("/api/v1/movies").header("Origin", PAGES))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/actuator/health").header("Origin", PAGES))
                .andExpect(status().isForbidden());
    }

    @Test
    void otherOrigin_cannotReadHealth() throws Exception {
        mockMvc.perform(get("/actuator/health").header("Origin", PAGES + ".example.org"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenProvider jwt;
    @MockitoBean private AuthService auth;
    @MockitoBean private BookingService bookings;
    @MockitoBean private MovieService movies;
    @MockitoBean private ShowtimeService showtimes;
    @MockitoBean private GenreService genres;
    @MockitoBean private HallService halls;
    @MockitoBean private SeatService seats;
    @MockitoBean private CinemaService cinemas;
    @MockitoBean private UserRepository users;

    @Test
    void anonymousBookingRequest_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/my-bookings")).andExpect(status().isUnauthorized());
        verifyNoInteractions(bookings);
    }

    @Test
    void logout_requiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isUnauthorized());
        verifyNoInteractions(auth);
    }

    @Test
    void malformedBearer_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/bookings/my-bookings").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(bookings, users);
    }

    @Test
    void refreshToken_cannotAuthenticateApiRequest() throws Exception {
        String token = jwt.generateRefreshToken(account(Role.CUSTOMER));

        mockMvc.perform(get("/api/v1/bookings/my-bookings").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid token"));

        verifyNoInteractions(users, bookings);
    }

    @ParameterizedTest
    @ValueSource(strings = {"movies", "cinemas", "genres", "halls", "seats", "showtimes"})
    void catalogWrites_requireAdmin(String resource) throws Exception {
        String path = "/api/v1/" + resource;
        String customer = bearer(Role.CUSTOMER);
        // Security must reject the request before MVC attempts to read the body.
        for (var request : java.util.List.of(post(path), put(path + "/8"), delete(path + "/8"))) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
            mockMvc.perform(request.header("Authorization", customer)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(movies, cinemas, genres, halls, seats, showtimes);
    }

    @Test
    void customer_cannotReadAdminBookingList() throws Exception {
        mockMvc.perform(get("/api/v1/bookings")
                .header("Authorization", bearer(Role.CUSTOMER)))
                .andExpect(status().isForbidden());

        verify(users).findByEmail("reader@example.com");
        verifyNoInteractions(bookings);
    }

    @Test
    void admin_canDeleteMovie() throws Exception {
        mockMvc.perform(delete("/api/v1/movies/5").header("Authorization", bearer(Role.ADMIN)))
                .andExpect(status().isNoContent());
        verify(movies).delete(5L);
    }

    @Test
    void cancelPreflight_allowsPatchFromConfiguredFrontend() throws Exception {
        mockMvc.perform(options("/api/v1/bookings/3/cancel")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "PATCH")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods", org.hamcrest.Matchers.containsString("PATCH")));
        verifyNoInteractions(bookings);
    }

    private User account(Role role) {
        User user = new User();
        user.setId(7L);
        user.setEmail("reader@example.com");
        user.setPassword("unused");
        user.setRole(role);
        return user;
    }

    private String bearer(Role role) {
        User user = account(role);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        return "Bearer " + jwt.generateAccessToken(user);
    }
}
