package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.HallDTO;
import com.example.TicketBooking.exception.*;
import com.example.TicketBooking.service.HallService;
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

@WebMvcTest(HallController.class)
@Import(MvcSecurityConfig.class)
class HallControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HallService hallService;

    private static final String BASE = "/api/v1/halls";
    private static final String BODY = """
            {"name":"Room","cinemaId":2}
            """;

    @Test
    void list_public_filtersByCinemaId() throws Exception {
        when(hallService.getAll(2L)).thenReturn(List.of(HallDTO.builder().id(8L).build()));
        mockMvc.perform(get(BASE).param("cinemaId", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8));
    }

    @Test
    void list_withoutFilter_passesNull() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        verify(hallService).getAll(null);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_bindsBodyAndReturns201() throws Exception {
        when(hallService.create(argThat(r -> Long.valueOf(2).equals(r.getCinemaId()) && "Room".equals(r.getName()))))
                .thenReturn(HallDTO.builder().id(8L).build());
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsPathAndBody() throws Exception {
        when(hallService.update(eq(8L), argThat(r -> Long.valueOf(2).equals(r.getCinemaId()) && "Room".equals(r.getName()))))
                .thenReturn(HallDTO.builder().id(8L).build());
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
        verify(hallService).delete(8L);
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("name", BODY.replace("\"name\":\"Room\"", "\"name\":\" \"")),
                Arguments.of("name", BODY.replace("\"name\":\"Room\"", "\"name\":\"" + "x".repeat(51) + "\"")),
                Arguments.of("cinemaId", BODY.replace(",\"cinemaId\":2", "")));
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
        verifyNoInteractions(hallService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceNotFound_returns404() throws Exception {
        when(hallService.update(eq(8L), any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_resourceInUse_returns409() throws Exception {
        doThrow(new ResourceInUseException("Request rejected")).when(hallService).delete(8L);
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void post_resourceNotFound_returns404() throws Exception {
        when(hallService.create(any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }
}
