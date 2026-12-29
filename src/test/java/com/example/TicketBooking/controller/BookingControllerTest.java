package com.example.TicketBooking.controller;

import com.example.TicketBooking.dto.*;
import com.example.TicketBooking.entity.Status;
import com.example.TicketBooking.entity.User;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.exception.SeatAlreadyBookedException;
import com.example.TicketBooking.repository.UserRepository;
import com.example.TicketBooking.service.BookingService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.*;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookingController.class)
@Import(MvcSecurityConfig.class)
@WithMockUser(username = "reader@example.com", roles = "CUSTOMER")
class BookingControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingService bookingService;

    @MockitoBean
    private UserRepository userRepository;

    @BeforeEach
    void setUpUser() {
        User user = new User();
        user.setId(7L);
        user.setEmail("reader@example.com");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    private static final String BASE = "/api/v1/bookings";
    private static final String REQUEST = "{\"showtimeId\":2,\"seatIds\":[10,11]}";

    @ParameterizedTest
    @ValueSource(strings = {"[]", "[null]", "[0]", "[-1]"})
    void create_invalidSeats_returns400(String ids) throws Exception {
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content("{\"showtimeId\":2,\"seatIds\":" + ids + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors").isNotEmpty());
        verifyNoInteractions(bookingService);
    }

    @Test
    void create_valid_passesPrincipalAndSeatIds() throws Exception {
        BookingResponseDTO response = new BookingResponseDTO();

        response.setStatus(Status.CONFIRMED);
        when(bookingService.createBooking(eq(7L), any())).thenReturn(response);

        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        ArgumentCaptor<BookingCreateDTO> captor = ArgumentCaptor.forClass(BookingCreateDTO.class);

        verify(bookingService).createBooking(eq(7L), captor.capture());

        assertThat(captor.getValue().getShowtimeId()).isEqualTo(2L);

        assertThat(captor.getValue().getSeatIds())
                .containsExactly(10L, 11L);
    }

    @Test
    void create_reservedSeat_returns409() throws Exception {
        when(bookingService.createBooking(eq(7L), any())).thenThrow(new SeatAlreadyBookedException("A10"));
        mockMvc.perform(post(BASE)
                        .contentType(APPLICATION_JSON).content(REQUEST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SEAT_ALREADY_BOOKED"));
    }

    @Test
    void myBookings_usesAuthenticatedUser() throws Exception {
        when(bookingService.getMyBookings(7L)).thenReturn(List.of());
        mockMvc.perform(get(BASE + "/my-bookings"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        verify(bookingService).getMyBookings(7L);
    }

    @Test
    void detail_notFound_returns404() throws Exception {
        when(bookingService.getBookingDetail(3L, 7L)).thenThrow(new ResourceNotFoundException("Booking not found"));
        mockMvc.perform(get(BASE + "/3"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void cancel_valid_returnsCancelledBooking() throws Exception {
        BookingResponseDTO response = new BookingResponseDTO();
        response.setStatus(Status.CANCELLED);
        when(bookingService.cancelBooking(3L, 7L)).thenReturn(response);
        mockMvc.perform(patch(BASE + "/3/cancel"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        verify(bookingService).cancelBooking(3L, 7L);
    }

    @ParameterizedTest
    @EnumSource(Status.class)
    @WithMockUser(roles = "ADMIN")
    void adminList_bindsStatusAndPage(Status status) throws Exception {
        Pageable pageable = PageRequest.of(2, 5, Sort.by("createdAt").descending());
        BookingSummaryDTO booking = new BookingSummaryDTO();
        booking.setStatus(status);

        Page<BookingSummaryDTO> summary = new PageImpl<>(List.of(booking), pageable, 11);
        when(bookingService.getAllBookingsForAdmin(eq(status), any(Pageable.class))).thenReturn(summary);

        mockMvc.perform(get(BASE)
                        .param("status", status.name())
                        .param("page", "2")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status")
                        .value(status.name()))
                .andExpect(jsonPath("$.number").value(2))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(11));
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(bookingService).getAllBookingsForAdmin(eq(status), captor.capture());

        Pageable page = captor.getValue();
        assertThat(page.getPageNumber()).isEqualTo(2);
        assertThat(page.getPageSize()).isEqualTo(5);

        assertThat(page.getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(page.getSort().getOrderFor("createdAt").isDescending()).isTrue();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminList_withoutStatus_usesDefaultPagination() throws Exception {
        when(bookingService.getAllBookingsForAdmin(isNull(), any(Pageable.class)))
                .thenAnswer(call -> Page.empty(call.getArgument(1, Pageable.class)));

        // Leave all parameters out so Spring applies @PageableDefault.
        mockMvc.perform(get(BASE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(bookingService).getAllBookingsForAdmin(isNull(), captor.capture());
        assertThat(captor.getValue()).isEqualTo(PageRequest.of(0, 20, Sort.by("createdAt").descending()));
    }
}
