package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.ShowtimeDTO;
import com.example.TicketBooking.exception.*;
import com.example.TicketBooking.service.ShowtimeService;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ShowtimeController.class)
@Import(MvcSecurityConfig.class)
class ShowtimeControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShowtimeService showtimeService;

    private static final String BASE = "/api/v1/showtimes";
    private static final String BODY = """
            {"startTime":"2099-03-10T10:00:00","endTime":"2099-03-10T12:00:00","price":100,"movieId":4,"hallId":3}
            """;

    @Test
    void list_public_filtersByMovieId() throws Exception {
        when(showtimeService.getUpcomingByMovie(4L)).thenReturn(List.of(ShowtimeDTO.builder().id(8L).build()));
        mockMvc.perform(get(BASE).param("movieId", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8));
    }

    @Test
    void list_withoutFilter_returnsPage() throws Exception {
        when(showtimeService.getUpcoming(any(Pageable.class))).thenAnswer(call ->
                new PageImpl<>(List.of(ShowtimeDTO.builder().id(8L).build()), call.getArgument(0), 1));
        mockMvc.perform(get(BASE)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_admin_bindsBodyAndReturns201() throws Exception {
        when(showtimeService.create(argThat(r -> Long.valueOf(4).equals(r.getMovieId()) && Long.valueOf(3).equals(r.getHallId()) && r.getPrice().intValueExact() == 100)))
                .thenReturn(ShowtimeDTO.builder().id(8L).build());
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void update_admin_bindsPathAndBody() throws Exception {
        when(showtimeService.update(eq(8L), argThat(r -> Long.valueOf(4).equals(r.getMovieId()) && Long.valueOf(3).equals(r.getHallId()) && r.getPrice().intValueExact() == 100)))
                .thenReturn(ShowtimeDTO.builder().id(8L).build());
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
        verify(showtimeService).delete(8L);
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("startTime", BODY.replace("2099-03-10T10", "2000-03-10T10")),
                Arguments.of("startTime", BODY.replace("\"startTime\":\"2099-03-10T10:00:00\",", "")),
                Arguments.of("endTime", BODY.replace(",\"endTime\":\"2099-03-10T12:00:00\"", "")),
                Arguments.of("movieId", BODY.replace(",\"movieId\":4", "")),
                Arguments.of("hallId", BODY.replace(",\"hallId\":3", "")),
                Arguments.of("price", BODY.replace("\"price\":100", "\"price\":0")),
                Arguments.of("price", BODY.replace("\"price\":100", "\"price\":-1")),
                Arguments.of("price", BODY.replace(",\"price\":100", "")));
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
        verifyNoInteractions(showtimeService);
    }

    @ParameterizedTest
    @WithMockUser(roles = "ADMIN")
    @ValueSource(strings = {
            "2099-03-10T12:00:00",
            "2099-03-10T13:00:00"
    })
    void showtime_invalidTimeRange_returns400(String startTime) throws Exception {
        String body = BODY.replace("2099-03-10T10:00:00", startTime);

        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.showtimeCreateDTO").exists());
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.showtimeCreateDTO").exists());
        verifyNoInteractions(showtimeService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceNotFound_returns404() throws Exception {
        when(showtimeService.update(eq(8L), any())).thenThrow(new ResourceNotFoundException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_resourceInUse_returns409() throws Exception {
        doThrow(new ResourceInUseException("Request rejected")).when(showtimeService).delete(8L);
        mockMvc.perform(delete(BASE + "/8"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void post_showtimeConflict_returns409() throws Exception {
        when(showtimeService.create(any())).thenThrow(new ShowtimeConflictException());
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SHOWTIME_CONFLICT"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void put_resourceInUse_returns409() throws Exception {
        when(showtimeService.update(eq(8L), any())).thenThrow(new ResourceInUseException("Request rejected"));
        mockMvc.perform(put(BASE + "/8")
                        .contentType(APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_IN_USE"));
    }
}
