package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.MovieResponseDTO;
import com.example.TicketBooking.dto.MovieSummaryDTO;
import com.example.TicketBooking.service.MovieService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MovieController.class)
@Import(MvcSecurityConfig.class)
class MovieControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MovieService movieService;

    private static final String BASE = "/api/v1/movies";
    private static final String MOVIE = """
            {"title":"Demo","durationMinutes":120,"genreIds":[2]}
            """;

    @Test
    void detail_public_returnsGenreNames() throws Exception {
        MovieResponseDTO response = new MovieResponseDTO();
        response.setGenreNames(List.of("Drama"));
        when(movieService.getMovieDetail(5L)).thenReturn(response);
        mockMvc.perform(get(BASE + "/5")).andExpect(status().isOk())
                .andExpect(jsonPath("$.genreNames[0]").value("Drama"));
    }

    @Test
    void search_public_passesKeyword() throws Exception {
        MovieSummaryDTO movie = new MovieSummaryDTO();
        movie.setTitle("Demo");
        when(movieService.searchByTitle("dem")).thenReturn(List.of(movie));
        mockMvc.perform(get(BASE + "/search").param("keyword", "dem"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Demo"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_returns201() throws Exception {
        MovieResponseDTO movie = new MovieResponseDTO();
        movie.setId(5L);
        when(movieService.create(any())).thenReturn(movie);
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(MOVIE))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsMovieId() throws Exception {
        MovieResponseDTO movie = new MovieResponseDTO();
        movie.setTitle("Demo");
        when(movieService.update(eq(5L), any())).thenReturn(movie);
        mockMvc.perform(put(BASE + "/5")
                        .contentType(APPLICATION_JSON).content(MOVIE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Demo"));
    }

    @Test
    void list_public_bindsPageAndSort() throws Exception {
        PageRequest pageable = PageRequest.of(2, 5, Sort.by("title").descending());
        MovieSummaryDTO movie = new MovieSummaryDTO();
        movie.setId(1L);
        movie.setTitle("Inception");

        Page<MovieSummaryDTO> summary = new PageImpl<>(List.of(movie), pageable, 11);
        when(movieService.getMoviesPaged(pageable)).thenReturn(summary);

        mockMvc.perform(get(BASE)
                        .param("page", "2")
                        .param("size", "5")
                        .param("sort", "title,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Inception"))
                .andExpect(jsonPath("$.number").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(11));

        verify(movieService).getMoviesPaged(pageable);
    }

}
