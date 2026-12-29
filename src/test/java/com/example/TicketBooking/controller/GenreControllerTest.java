package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.GenreDTO;
import com.example.TicketBooking.exception.*;
import com.example.TicketBooking.service.GenreService;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GenreController.class)
@Import(MvcSecurityConfig.class)
class GenreControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GenreService genreService;

    private static final String BASE = "/api/v1/genres";
    private static final String BODY = """
            {"name":"Drama"}
            """;

    @Test
    void list_public() throws Exception {
        when(genreService.getAll()).thenReturn(List.of(GenreDTO.builder().id(8L).build()));
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_bindsBodyAndReturns201() throws Exception {
        // Given
        GenreDTO request = new GenreDTO(null, "Drama");
        when(genreService.create(argThat(r -> "Drama".equals(r.getName()))))
                .thenReturn(new GenreDTO(8L, "Drama"));

        // When + Then
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.name").value("Drama"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsPathAndBody() throws Exception {
        when(genreService.update(eq(8L), argThat(r -> "Drama".equals(r.getName()))))
                .thenReturn(GenreDTO.builder().id(8L).build());
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_admin_returns204() throws Exception {
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isNoContent());
        verify(genreService).delete(8L);
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("name", BODY.replace("\"name\":\"Drama\"", "\"name\":\" \"")),
                Arguments.of("name", BODY.replace("\"name\":\"Drama\"", "\"name\":\"" + "x".repeat(51) + "\"")));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    @WithMockUser(roles = "ADMIN")
    void invalidBody_returnsFieldError(String field, String body) throws Exception {
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).exists());
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + field).exists());
        verifyNoInteractions(genreService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceNotFound_returns404() throws Exception {
        when(genreService.update(eq(8L), any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_resourceInUse_returns409() throws Exception {
        doThrow(new ResourceInUseException("Request rejected")).when(genreService).delete(8L);
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void post_duplicateResource_returns409() throws Exception {
        when(genreService.create(any())).thenThrow(new DuplicateResourceException("Request rejected"));
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
    }
}
