package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.BookingCreateDTO;
import com.example.TicketBooking.dto.BookingResponseDTO;
import com.example.TicketBooking.dto.BookingSummaryDTO;
import com.example.TicketBooking.entity.*;
import com.example.TicketBooking.exception.BusinessException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.exception.SeatAlreadyBookedException;
import com.example.TicketBooking.mapper.BookingMapper;
import com.example.TicketBooking.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {
    private static final long USER_ID = 1L;
    private static final long SHOWTIME_ID = 2L;
    private static final long BOOKING_ID = 3L;
    private static final long HALL_ID = 4L;

    @Mock BookingRepository bookingRepository;
    @Mock BookingSeatRepository bookingSeatRepository;
    @Mock ShowtimeRepository showtimeRepository;
    @Mock SeatRepository seatRepository;
    @Mock UserRepository userRepository;
    @Mock BookingMapper bookingMapper;
    @InjectMocks BookingService service;
    @Captor ArgumentCaptor<Booking> bookingCaptor;
    @Captor ArgumentCaptor<List<BookingSeat>> seatsCaptor;

    @Test
    void getAllBookingsWithBookingSeats_returnsRepositoryResults() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findAllWithBookingSeats()).thenReturn(List.of(booking));

        assertThat(service.getAllBookingsWithBookingSeats()).containsExactly(booking);
    }

    @Test
    void getBookingByIdWithBookingSeats_returnsExistingBooking() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThat(service.getBookingByIdWithBookingSeats(BOOKING_ID)).containsSame(booking);
    }

    @Test
    void getBookingByIdWithBookingSeats_missing_returnsEmpty() {
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.empty());

        assertThat(service.getBookingByIdWithBookingSeats(BOOKING_ID)).isEmpty();
        verify(bookingRepository).findByIdWithBookingSeats(BOOKING_ID);
    }

    // createBooking

    @Test
    void create_showtimeNotFound_throws() {
        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createBooking(USER_ID, request(10L)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Showtime not found");

        verifyNoInteractions(seatRepository, bookingSeatRepository, userRepository,
                bookingRepository, bookingMapper);
    }

    @Test
    void create_showtimeAlreadyStarted_throws() {
        Showtime showtime = futureShowtime();
        showtime.setStartTime(LocalDateTime.now().minusHours(1));

        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(showtime));

        assertThatThrownBy(() -> service.createBooking(USER_ID, request(10L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Showtime has already started");

        verifyNoInteractions(seatRepository, bookingSeatRepository, userRepository,
                bookingRepository, bookingMapper);
    }

    @Test
    void create_duplicateSeatIds_throws() {
        Showtime showtime = futureShowtime();
        BookingCreateDTO request = request(10L, 90L, 10L);

        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(showtime));

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Seat IDs must not contain duplicates");

        verifyNoInteractions(seatRepository, bookingSeatRepository, userRepository,
                bookingRepository, bookingMapper);
    }

    @Test
    void create_someSeatsMissing_throws() {
        BookingCreateDTO request = request(10L, 99L);
        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(futureShowtime()));
        when(seatRepository.findAllById(request.getSeatIds()))
                .thenReturn(List.of(seat(10L, SeatType.STANDARD)));

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Some seats do not exist");

        verifyNoInteractions(bookingSeatRepository, userRepository, bookingRepository, bookingMapper);
    }

    @Test
    void create_seatBelongsToDifferentHall_throws() {
        BookingCreateDTO request = request(10L, 11L);
        Seat seat1 = seat(10L, SeatType.STANDARD);
        Seat seat2 = seat(11L, SeatType.VIP);
        Hall hall = new Hall();
        hall.setId(3L);

        seat2.setHall(hall);

        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(futureShowtime()));
        when(seatRepository.findAllById(request.getSeatIds()))
                .thenReturn(List.of(seat1, seat2));

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Seat does not belong to the hall of this showtime");

        verifyNoInteractions(bookingSeatRepository, userRepository, bookingRepository, bookingMapper);
    }

    @Test
    void create_seatAlreadyBooked_throws() {
        BookingCreateDTO request = request(10L, 11L);
        Showtime showtime = futureShowtime();
        Seat seat1 = seat(10L, SeatType.STANDARD);
        Seat seat2 = seat(11L, SeatType.VIP);

        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(showtime));
        when(seatRepository.findAllById(request.getSeatIds()))
                .thenReturn(List.of(seat1, seat2));
        when(bookingSeatRepository
                .existsByShowtimeIdAndSeat_IdAndReleasedAtIsNull(showtime.getId(), seat1.getId()))
                .thenReturn(false);

        when(bookingSeatRepository
                .existsByShowtimeIdAndSeat_IdAndReleasedAtIsNull(showtime.getId(), seat2.getId()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(SeatAlreadyBookedException.class)
                .hasMessage("Seat A11 has already been booked");

        verify(bookingSeatRepository, never()).saveAll(any());
        verifyNoInteractions(userRepository, bookingRepository, bookingMapper);
    }

    @Test
    void create_userNotFound_throws() {
        BookingCreateDTO request = request(10L);
        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(futureShowtime()));
        when(seatRepository.findAllById(request.getSeatIds()))
                .thenReturn(List.of(seat(10L, SeatType.STANDARD)));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("User not found");

        verifyNoInteractions(bookingRepository, bookingMapper);
        verify(bookingSeatRepository, never()).saveAll(any());
    }

    @Test
    void create_missingSeatType_throwsBeforeSaving() {
        BookingCreateDTO request = request(10L);
        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(futureShowtime()));
        when(seatRepository.findAllById(request.getSeatIds())).thenReturn(List.of(seat(10L, null)));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(USER_ID)));

        assertThatThrownBy(() -> service.createBooking(USER_ID, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Cannot book a seat without a seat type");

        verifyNoInteractions(bookingRepository, bookingMapper);
        verify(bookingSeatRepository, never()).saveAll(any());
    }

    @ParameterizedTest(name = "{0}: {1} -> {2}")
    @CsvSource({
            "STANDARD, 100000, 100000",
            "VIP,      100000, 150000",
            "COUPLE,   100000, 200000",
            "VIP,      100.01, 150.02"
    })
    void create_singleSeat_calculatesCorrectPrice(
            SeatType seatType, BigDecimal basePrice, BigDecimal expectedPrice) {
        BookingCreateDTO request = request(10L);
        Showtime showtime = futureShowtime();
        showtime.setPrice(basePrice);
        Seat seat = seat(10L, seatType);
        stubAvailableSeats(request, showtime, List.of(seat), user(USER_ID));

        service.createBooking(USER_ID, request);

        verify(bookingRepository).save(bookingCaptor.capture());
        verify(bookingSeatRepository).saveAll(seatsCaptor.capture());
        assertThat(bookingCaptor.getValue().getTotalPrice()).isEqualByComparingTo(expectedPrice);
        assertThat(seatsCaptor.getValue()).singleElement().satisfies(row ->
                assertThat(row.getPrice()).isEqualByComparingTo(expectedPrice));
    }

    @Test
    void create_mixedSeatTypes_calculatesTotalPrice() {
        BookingCreateDTO request = request(10L, 11L, 12L, 13L);
        Showtime showtime = futureShowtime();
        showtime.setPrice(new BigDecimal("100.01"));
        List<Seat> seats = List.of(seat(10L, SeatType.STANDARD), seat(11L, SeatType.VIP),
                seat(12L, SeatType.VIP), seat(13L, SeatType.COUPLE));
        stubAvailableSeats(request, showtime, seats, user(USER_ID));

        service.createBooking(USER_ID, request);

        verify(bookingRepository).save(bookingCaptor.capture());
        verify(bookingSeatRepository).saveAll(seatsCaptor.capture());
        // Rounding each VIP seat first gives 600.07. Rounding the final sum would give 600.06.
        assertThat(bookingCaptor.getValue().getTotalPrice()).isEqualByComparingTo("600.07");
        assertThat(seatsCaptor.getValue())
                .extracting(row -> row.getSeat().getId(), BookingSeat::getPrice)
                .containsExactlyInAnyOrder(
                        tuple(10L, new BigDecimal("100.01")),
                        tuple(11L, new BigDecimal("150.02")),
                        tuple(12L, new BigDecimal("150.02")),
                        tuple(13L, new BigDecimal("200.02")));
    }

    @Test
    void create_valid_savesBookingAndBookingSeats() {
        BookingCreateDTO request = request(10L, 11L);
        Showtime showtime = futureShowtime();
        User owner = user(USER_ID);
        Seat standard = seat(10L, SeatType.STANDARD);
        Seat vip = seat(11L, SeatType.VIP);
        stubAvailableSeats(request, showtime, List.of(standard, vip), owner);
        BookingResponseDTO response = new BookingResponseDTO();
        when(bookingMapper.toResponseDTO(any(Booking.class))).thenReturn(response);

        BookingResponseDTO result = service.createBooking(USER_ID, request);

        verify(bookingRepository).save(bookingCaptor.capture());
        verify(bookingSeatRepository).saveAll(seatsCaptor.capture());
        Booking booking = bookingCaptor.getValue();
        List<BookingSeat> rows = seatsCaptor.getValue();
        assertThat(booking.getUser()).isSameAs(owner);
        assertThat(booking.getShowtime()).isSameAs(showtime);
        assertThat(booking.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(booking.getTotalPrice()).isEqualByComparingTo("250000");
        assertThat(rows).extracting(BookingSeat::getSeat).containsExactlyInAnyOrder(standard, vip);
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.getBooking()).isSameAs(booking);
            assertThat(row.getShowtimeId()).isEqualTo(SHOWTIME_ID);
            assertThat(row.getReleasedAt()).isNull();
        });
        assertThat(booking.getBookingSeats()).containsExactlyInAnyOrderElementsOf(rows);
        verify(bookingMapper).toResponseDTO(same(booking));
        assertThat(result).isSameAs(response);
    }

    // cancelBooking

    @Test
    void cancel_bookingNotFound_throws() {
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancelBooking(BOOKING_ID, USER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Booking not found");

        verifyNoInteractions(bookingMapper);
    }

    @Test
    void cancel_notOwner_throws() {
        Booking booking = confirmedBooking();
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancelBooking(BOOKING_ID, 99L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Booking not found");

        assertThat(booking.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(booking.getBookingSeats()).allSatisfy(row -> assertThat(row.getReleasedAt()).isNull());
        verifyNoInteractions(bookingMapper);
    }

    @Test
    void cancel_alreadyCancelled_throws() {
        Booking booking = confirmedBooking();
        booking.setStatus(Status.CANCELLED);
        Instant originalRelease = Instant.now().minusSeconds(3600);
        booking.getBookingSeats().forEach(row -> row.setReleasedAt(originalRelease));
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancelBooking(BOOKING_ID, USER_ID))
                .isInstanceOf(BusinessException.class).hasMessage("Booking has already been cancelled");

        assertThat(booking.getStatus()).isEqualTo(Status.CANCELLED);
        assertThat(booking.getBookingSeats()).extracting(BookingSeat::getReleasedAt)
                .containsExactly(originalRelease, originalRelease);
        verifyNoInteractions(bookingMapper);
    }

    @Test
    void cancel_showtimeStarted_throws() {
        Booking booking = confirmedBooking();
        booking.getShowtime().setStartTime(LocalDateTime.now().minusHours(1));
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancelBooking(BOOKING_ID, USER_ID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Cannot cancel a booking after the showtime has started");

        assertThat(booking.getStatus()).isEqualTo(Status.CONFIRMED);
        assertThat(booking.getBookingSeats()).allSatisfy(row -> assertThat(row.getReleasedAt()).isNull());
        verifyNoInteractions(bookingMapper);
    }

    @Test
    void cancel_valid_changesStatusAndReleasesAllSeats() {
        Booking booking = confirmedBooking();
        BookingResponseDTO response = new BookingResponseDTO();
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toResponseDTO(booking)).thenReturn(response);

        Instant before = Instant.now();
        BookingResponseDTO result = service.cancelBooking(BOOKING_ID, USER_ID);
        Instant after = Instant.now();

        assertThat(booking.getStatus()).isEqualTo(Status.CANCELLED);
        // Keep the history rows and release all seats at the same instant.
        assertThat(booking.getBookingSeats()).hasSize(2);
        Instant releasedAt = booking.getBookingSeats().getFirst().getReleasedAt();
        assertThat(releasedAt).isBetween(before, after);
        assertThat(booking.getBookingSeats()).extracting(BookingSeat::getReleasedAt)
                .containsExactly(releasedAt, releasedAt);
        assertThat(result).isSameAs(response);
    }

    // getBookingDetail

    @Test
    void getDetail_notFound_throws() {
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBookingDetail(BOOKING_ID, USER_ID))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Booking not found");

        verifyNoInteractions(bookingMapper);
    }

    @Test
    void getDetail_notOwner_throws() {
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID))
                .thenReturn(Optional.of(confirmedBooking()));

        assertThatThrownBy(() -> service.getBookingDetail(BOOKING_ID, 99L))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Booking not found");

        verifyNoInteractions(bookingMapper);
    }

    @Test
    void getDetail_found_returnsDTO() {
        Booking booking = confirmedBooking();
        BookingResponseDTO response = new BookingResponseDTO();
        when(bookingRepository.findByIdWithBookingSeats(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toResponseDTO(booking)).thenReturn(response);

        assertThat(service.getBookingDetail(BOOKING_ID, USER_ID)).isSameAs(response);
    }

    // getMyBookings

    @Test
    void getMyBookings_returnsMappedList() {
        List<Booking> bookings = List.of(confirmedBooking());
        BookingSummaryDTO summary = new BookingSummaryDTO();
        when(bookingRepository.findByUser_IdOrderByBookingTimeDesc(USER_ID)).thenReturn(bookings);
        when(bookingMapper.toSummaryDTOList(bookings)).thenReturn(List.of(summary));

        assertThat(service.getMyBookings(USER_ID)).containsExactly(summary);
    }

    @Test
    void getMyBookings_noBookings_returnsEmptyList() {
        when(bookingRepository.findByUser_IdOrderByBookingTimeDesc(USER_ID)).thenReturn(List.of());
        when(bookingMapper.toSummaryDTOList(List.of())).thenReturn(List.of());

        assertThat(service.getMyBookings(USER_ID)).isEmpty();
        verify(bookingRepository).findByUser_IdOrderByBookingTimeDesc(USER_ID);
    }

    // getAllBookingsForAdmin

    @Test
    void getAllForAdmin_withoutStatus_callsFindAll() {
        PageRequest pageable = PageRequest.of(2, 5);
        Booking booking = confirmedBooking();
        BookingSummaryDTO summary = new BookingSummaryDTO();
        when(bookingRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(booking), pageable, 11));
        when(bookingMapper.toSummaryDTO(booking)).thenReturn(summary);

        var result = service.getAllBookingsForAdmin(null, pageable);

        assertThat(result.getContent()).containsExactly(summary);
        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(11);
        verify(bookingRepository, never()).findByStatus(any(), any());
    }

    @Test
    void getAllForAdmin_withStatus_filtersByStatus() {
        PageRequest pageable = PageRequest.of(1, 5);
        Booking booking = confirmedBooking();
        booking.setStatus(Status.CANCELLED);
        BookingSummaryDTO summary = new BookingSummaryDTO();
        when(bookingRepository.findByStatus(Status.CANCELLED, pageable))
                .thenReturn(new PageImpl<>(List.of(booking), pageable, 6));
        when(bookingMapper.toSummaryDTO(booking)).thenReturn(summary);

        var result = service.getAllBookingsForAdmin(Status.CANCELLED, pageable);

        assertThat(result.getContent()).containsExactly(summary);
        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(6);
        assertThat(result.getTotalPages()).isEqualTo(2);
        verify(bookingRepository).findByStatus(Status.CANCELLED, pageable);
        verify(bookingRepository, never()).findAll(any(Pageable.class));
    }

    private void stubAvailableSeats(BookingCreateDTO request, Showtime showtime, List<Seat> seats, User owner) {
        when(showtimeRepository.findById(SHOWTIME_ID)).thenReturn(Optional.of(showtime));
        when(seatRepository.findAllById(request.getSeatIds())).thenReturn(seats);
        for (Seat seat : seats) {
            when(bookingSeatRepository.existsByShowtimeIdAndSeat_IdAndReleasedAtIsNull(
                    SHOWTIME_ID, seat.getId())).thenReturn(false);
        }
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(owner));
    }

    // Fresh objects for each test. Stub only the calls needed by the scenario.
    private BookingCreateDTO request(Long... seatIds) {
        return new BookingCreateDTO(SHOWTIME_ID, List.of(seatIds));
    }

    private User user(long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private Hall hall() {
        Hall hall = new Hall();
        hall.setId(HALL_ID);
        return hall;
    }

    private Showtime futureShowtime() {
        Showtime showtime = new Showtime();
        showtime.setId(SHOWTIME_ID);
        showtime.setHall(hall());
        showtime.setStartTime(LocalDateTime.now().plusDays(1));
        showtime.setPrice(new BigDecimal("100000"));
        return showtime;
    }

    private Seat seat(long id, SeatType type) {
        Seat seat = new Seat();
        seat.setId(id);
        seat.setSeatCode("A" + id);
        seat.setSeatType(type);
        seat.setHall(hall());
        return seat;
    }

    private Booking confirmedBooking() {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setUser(user(USER_ID));
        booking.setShowtime(futureShowtime());
        booking.setStatus(Status.CONFIRMED);
        booking.setBookingSeats(List.of(
                bookingSeat(booking, seat(10L, SeatType.STANDARD)),
                bookingSeat(booking, seat(11L, SeatType.VIP))));
        return booking;
    }

    private BookingSeat bookingSeat(Booking booking, Seat seat) {
        BookingSeat row = new BookingSeat();
        row.setBooking(booking);
        row.setSeat(seat);
        row.setShowtimeId(booking.getShowtime().getId());
        return row;
    }
}
