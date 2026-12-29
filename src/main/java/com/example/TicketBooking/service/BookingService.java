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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class BookingService {
    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final ShowtimeRepository showtimeRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final BookingMapper bookingMapper;

    public List<Booking> getAllBookingsWithBookingSeats() {
        return bookingRepository.findAllWithBookingSeats();
    }

    public Optional<Booking> getBookingByIdWithBookingSeats(Long bookingId) {
        return bookingRepository.findByIdWithBookingSeats(bookingId);
    }

    @Transactional
    public BookingResponseDTO createBooking(Long userId, BookingCreateDTO bookingCreateDTO) {
        Showtime showtime = showtimeRepository.findById(bookingCreateDTO.getShowtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Showtime not found"));

        if (!showtime.getStartTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Showtime has already started");
        }

        List<Long> seatIds = bookingCreateDTO.getSeatIds();

        if (new HashSet<>(seatIds).size() != seatIds.size()) {
            throw new BusinessException("Seat IDs must not contain duplicates");
        }

        List<Seat> seats = seatRepository.findAllById(bookingCreateDTO.getSeatIds());

        if (seats.size() != bookingCreateDTO.getSeatIds().size()) {
            throw new ResourceNotFoundException("Some seats do not exist");
        }

        for (Seat seat : seats) {
            if (!seat.getHall().getId().equals(showtime.getHall().getId())) {
                throw new BusinessException("Seat does not belong to the hall of this showtime");
            }
        }

        for (Seat seat : seats) {
            if (bookingSeatRepository.existsByShowtimeIdAndSeat_IdAndReleasedAtIsNull(
                    showtime.getId(), seat.getId())){
                throw new SeatAlreadyBookedException(seat.getSeatCode());
            }
        }

        Booking booking = new Booking();
        booking.setUser(userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found")));
        booking.setShowtime(showtime);
        booking.setStatus(Status.CONFIRMED);

        BigDecimal totalPrice = BigDecimal.ZERO;
        List<BookingSeat> bookingSeats = new ArrayList<>();
        for (Seat seat : seats) {
            BookingSeat bookingSeat = new BookingSeat();
            bookingSeat.setBooking(booking);
            bookingSeat.setSeat(seat);
            bookingSeat.setShowtimeId(showtime.getId());
            bookingSeat.setPrice(calculateSeatPrice(showtime.getPrice(), seat.getSeatType()));
            bookingSeats.add(bookingSeat);
            totalPrice = totalPrice.add(bookingSeat.getPrice());
        }

        booking.setTotalPrice(totalPrice);
        bookingRepository.save(booking);
        bookingSeatRepository.saveAll(bookingSeats);
        booking.setBookingSeats(bookingSeats);

        return bookingMapper.toResponseDTO(booking);
    }

    private BigDecimal calculateSeatPrice(BigDecimal basePrice, SeatType seatType) {
        if (seatType == null) {
            throw new BusinessException("Cannot book a seat without a seat type");
        }
        BigDecimal price = switch (seatType) {
            case STANDARD -> basePrice;
            case VIP -> basePrice.multiply(new BigDecimal("1.5"));
            case COUPLE -> basePrice.multiply(new BigDecimal("2.0"));
        };
        // Round each seat before summing so the total matches the stored prices.
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private Booking findOwnedBooking(Long bookingId, Long userId) {
        return bookingRepository.findByIdWithBookingSeats(bookingId)
                .filter(booking -> booking.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
    }

    @Transactional(readOnly = true)
    public List<BookingSummaryDTO> getMyBookings(Long userId) {
        List<Booking> bookings = bookingRepository.findByUser_IdOrderByBookingTimeDesc(userId);

        List<BookingSummaryDTO> bookingSummaryDTOS = bookingMapper.toSummaryDTOList(bookings);

        return bookingSummaryDTOS;
    }

    @Transactional(readOnly = true)
    public BookingResponseDTO getBookingDetail(Long bookingId, Long userId) {
        Booking booking = findOwnedBooking(bookingId, userId);

        return bookingMapper.toResponseDTO(booking);
    }

    @Transactional(readOnly = true)
    public Page<BookingSummaryDTO> getAllBookingsForAdmin(Status status, Pageable pageable) {
        Page<Booking> bookings;

        if (status != null) {
            bookings = bookingRepository.findByStatus(status, pageable);
        } else {
            bookings = bookingRepository.findAll(pageable);
        }

        return bookings.map(bookingMapper::toSummaryDTO);
    }

    @Transactional
    public BookingResponseDTO cancelBooking(Long bookingId, Long userId) {
        Booking booking = findOwnedBooking(bookingId, userId);

        if (booking.getStatus() == Status.CANCELLED) {
            throw new BusinessException("Booking has already been cancelled");
        }

        if (!booking.getShowtime().getStartTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Cannot cancel a booking after the showtime has started");
        }

        Instant releasedAt = Instant.now();

        for (BookingSeat bookingSeat : booking.getBookingSeats()) {
            bookingSeat.setReleasedAt(releasedAt);
        }

        booking.setStatus(Status.CANCELLED);

        return bookingMapper.toResponseDTO(booking);
    }
}
