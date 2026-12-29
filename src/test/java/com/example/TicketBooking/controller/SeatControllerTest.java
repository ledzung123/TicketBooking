package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.SeatDTO;
import com.example.TicketBooking.entity.SeatType;
import com.example.TicketBooking.exception.*;
import com.example.TicketBooking.service.SeatService;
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

@WebMvcTest(SeatController.class)
@Import(MvcSecurityConfig.class)
class SeatControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SeatService seatService;

    private static final String BASE = "/api/v1/seats";
    private static final String BODY = """
            {"seatCode":"A1","seatType":"VIP","hallId":3}
            """;

    @Test
    void list_public_filtersByHallId() throws Exception {
        when(seatService.getAll(3L)).thenReturn(List.of(SeatDTO.builder().id(8L).build()));
        mockMvc.perform(get(BASE).param("hallId", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8));
    }

    @Test
    void list_withoutFilter_passesNull() throws Exception {
        mockMvc.perform(get(BASE)).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        verify(seatService).getAll(null);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_bindsBodyAndReturns201() throws Exception {
        when(seatService.create(argThat(r -> "A1".equals(r.getSeatCode()) && r.getSeatType() == SeatType.VIP && Long.valueOf(3).equals(r.getHallId()))))
                .thenReturn(SeatDTO.builder().id(8L).build());
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsPathAndBody() throws Exception {
        when(seatService.update(eq(8L), argThat(r -> "A1".equals(r.getSeatCode()) && r.getSeatType() == SeatType.VIP && Long.valueOf(3).equals(r.getHallId()))))
                .thenReturn(SeatDTO.builder().id(8L).build());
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
        verify(seatService).delete(8L);
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("seatCode", BODY.replace("\"seatCode\":\"A1\"", "\"seatCode\":\" \"")),
                Arguments.of("seatCode", BODY.replace("\"seatCode\":\"A1\"", "\"seatCode\":\"" + "x".repeat(11) + "\"")),
                Arguments.of("hallId", BODY.replace(",\"hallId\":3", "")),
                Arguments.of("seatType", BODY.replace(",\"seatType\":\"VIP\"", "")));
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
        verifyNoInteractions(seatService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_unknownSeatType_returns400() throws Exception {
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY.replace("VIP", "UNKNOWN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(seatService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceNotFound_returns404() throws Exception {
        when(seatService.update(eq(8L), any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_resourceInUse_returns409() throws Exception {
        doThrow(new ResourceInUseException("Request rejected")).when(seatService).delete(8L);
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void post_duplicateResource_returns409() throws Exception {
        when(seatService.create(any())).thenThrow(new DuplicateResourceException("Request rejected"));
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_RESOURCE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceInUse_returns409() throws Exception {
        when(seatService.update(eq(8L), any())).thenThrow(new ResourceInUseException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }
}
