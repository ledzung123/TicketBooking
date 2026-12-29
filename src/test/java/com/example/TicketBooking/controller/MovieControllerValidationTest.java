package com.example.TicketBooking.controller;

import com.example.TicketBooking.service.MovieService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MovieController.class)
@Import(MvcSecurityConfig.class)
class MovieControllerValidationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MovieService movieService;

    @WithMockUser(roles = "ADMIN")
    @Test
    void create_emptyGenreIds_returns400BeforeCallingService() throws Exception {
        var result = mockMvc.perform(post("/api/v1/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Inception","durationMinutes":148,"genreIds":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertThat(result.getResolvedException())
                .isInstanceOfSatisfying(MethodArgumentNotValidException.class, error ->
                        assertThat(error.getBindingResult().getFieldErrors())
                                .extracting(field -> field.getField())
                                .containsExactly("genreIds"));
        verifyNoInteractions(movieService);
    }
}
