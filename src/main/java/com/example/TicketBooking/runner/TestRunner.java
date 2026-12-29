/*
package com.example.TicketBooking.runner;

import com.example.TicketBooking.entity.*;
import com.example.TicketBooking.repository.*;
import com.example.TicketBooking.service.BookingService;
import com.example.TicketBooking.service.MovieService;
import com.example.TicketBooking.service.ShowtimeService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class TestRunner implements CommandLineRunner {

    private final GenreRepository genreRepository;
    private final MovieRepository movieRepository;
    private final CinemaRepository cinemaRepository;
    private final HallRepository hallRepository;
    private final ShowtimeRepository showtimeRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;

    private final MovieService movieService;
    private final ShowtimeService showtimeService;
    private final BookingService bookingService;

    @Override
    @Transactional // Keep related entity writes in one transaction.
    public void run(String... args) {

        System.out.println("\n====== 1. CREATE SAMPLE DATA ======");

        // 1. Create genres.
        Genre action = new Genre();
        action.setName("Action");
        genreRepository.save(action);

        Genre sciFi = new Genre();
        sciFi.setName("Sci-Fi");
        genreRepository.save(sciFi);

        // 2. Create a movie with genres.
        Movie inception = new Movie();
        inception.setTitle("Inception");
        inception.setDurationMinutes(150);
        inception.setReleaseDate(LocalDateTime.of(2010, 7, 16, 13, 30));
        // Link the genres to the movie.
        Set<Genre> genres = new HashSet<>();
        genres.add(action);
        genres.add(sciFi);
        inception.setGenres(genres);
        movieRepository.save(inception);

        // 3. Create a cinema and hall.
        Cinema cgv = new Cinema();
        cgv.setName("CGV Diamond");
        cgv.setCity("Hanoi");
        cinemaRepository.save(cgv);

        Hall hall1 = new Hall();
        hall1.setName("Hall 1");
        hall1.setCinema(cgv);
        hallRepository.save(hall1);

        // 4. Schedule the movie in the hall.
        Showtime showtime1 = new Showtime();
        showtime1.setMovie(inception);
        showtime1.setHall(hall1);
        showtime1.setStartTime(LocalDateTime.now());
        showtime1.setEndTime(LocalDateTime.now().plusMinutes(150));
        showtime1.setPrice(new BigDecimal("100000"));
        showtimeRepository.save(showtime1);

        // 5. Create a seat.
        Seat seatA1 = new Seat();
        seatA1.setSeatCode("A1");
        seatA1.setSeatType(SeatType.STANDARD);
        seatA1.setHall(hall1);
        seatRepository.save(seatA1);

        // 6. Create a customer.
        User customer = new User();
        customer.setEmail("customer@test.com");
        customer.setPassword("123456");
        customer.setFullName("Nguyen Van A");
        customer.setRole(Role.CUSTOMER);
        userRepository.save(customer);

        // 7. Create a booking and its reserved seat.
        Booking booking = new Booking();
        booking.setUser(customer);
        booking.setShowtime(showtime1);
        booking.setTotalPrice(new BigDecimal("100000"));
        booking.setStatus(Status.CONFIRMED);
        bookingRepository.save(booking);

        BookingSeat bookingSeat = new BookingSeat();
        bookingSeat.setBooking(booking);
        bookingSeat.setSeat(seatA1);
        bookingSeat.setPrice(new BigDecimal("100000"));
        bookingSeatRepository.save(bookingSeat);
        // @PrePersist copies showtimeId from booking.showtime.

        System.out.println("====== SAMPLE DATA READY; CHECK N+1 QUERIES ======");

        // =================================================================
        // Check the console for unexpected extra queries.
        // =================================================================

        System.out.println("\n>>> TEST 1: Movie repository (expect one SELECT with JOIN)");
        movieService.getAllMoviesWithGenres();

        System.out.println("\n>>> TEST 2: Showtime repository (expect one SELECT with movie and hall JOINs)");
        showtimeService.getAllShowtimeWithMovieAndHall();

        System.out.println("\n>>> TEST 3: Booking repository (expect one SELECT with booking seats JOIN)");
        bookingService.getAllBookingsWithBookingSeats();

        System.out.println("\n====== CHECK COMPLETE ======\n");
    }
}*/
