package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.CinemaDTO;
import com.example.TicketBooking.exception.*;
import com.example.TicketBooking.service.CinemaService;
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

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CinemaController.class)
@Import(MvcSecurityConfig.class)
class CinemaControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CinemaService cinemaService;

    private static final String BASE = "/api/v1/cinemas";
    private static final String BODY = """
            {"name":"Star","city":"Hue","address":"Main"}
            """;

    @Test
    void list_public() throws Exception {
        when(cinemaService.getAllCinemas()).thenReturn(List.of(CinemaDTO.builder().id(8L).build()));
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_bindsBodyAndReturns201() throws Exception {
        when(cinemaService.create(argThat(r -> "Star".equals(r.getName()) && "Hue".equals(r.getCity()))))
                .thenReturn(CinemaDTO.builder().id(8L).build());
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsPathAndBody() throws Exception {
        when(cinemaService.update(eq(8L), argThat(r -> "Star".equals(r.getName()) && "Hue".equals(r.getCity()))))
                .thenReturn(CinemaDTO.builder().id(8L).build());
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
        verify(cinemaService).delete(8L);
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("name", BODY.replace("\"name\":\"Star\"", "\"name\":\" \"")),
                Arguments.of("name", BODY.replace("\"name\":\"Star\"", "\"name\":\"" + "x".repeat(151) + "\"")),
                Arguments.of("address", BODY.replace("\"address\":\"Main\"", "\"address\":\"" + "x".repeat(256) + "\"")),
                Arguments.of("city", BODY.replace("\"city\":\"Hue\"", "\"city\":\"" + "x".repeat(101) + "\"")));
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
        verifyNoInteractions(cinemaService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceNotFound_returns404() throws Exception {
        when(cinemaService.update(eq(8L), any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_resourceNotFound_returns404() throws Exception {
        doThrow(new ResourceNotFoundException("Request rejected")).when(cinemaService).delete(8L);
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }
}
