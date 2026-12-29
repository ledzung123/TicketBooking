package com.example.TicketBooking.integration;

import com.example.TicketBooking.dto.BookingCreateDTO;
import com.example.TicketBooking.dto.ShowtimeCreateDTO;
import com.example.TicketBooking.entity.Booking;
import com.example.TicketBooking.entity.Status;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.SeatAlreadyBookedException;
import com.example.TicketBooking.repository.BookingSeatRepository;
import com.example.TicketBooking.repository.ShowtimeRepository;
import com.example.TicketBooking.service.BookingService;
import com.example.TicketBooking.service.ShowtimeService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIf("databaseAvailable")
@AutoConfigureMockMvc
@Transactional
class BookingPostgresTest extends PostgresTestSupport {
    @Autowired JdbcTemplate jdbc;
    @Autowired BookingService service;
    @Autowired BookingSeatRepository bookingSeats;
    @Autowired ShowtimeRepository showtimes;
    @Autowired EntityManager entityManager;
    @Autowired MockMvc mockMvc;
    @Autowired TransactionTemplate transactions;
    @Autowired ShowtimeService showtimeService;

    private boolean fixturesCommitted;
    private Long secondHall;
    private final String customerEmail = UUID.randomUUID() + "@example.com";

    private static final long USER = 101L;
    private static final long HALL = 102L;
    private static final long SHOW = 103L;
    private static final long SEAT = 104L;
    private final LocalDateTime start = LocalDateTime.now().plusDays(2).withNano(0);
    private final LocalDateTime end = start.plusHours(2);

    @BeforeEach
    void seed() {
        jdbc.update("insert into users(id,email,full_name,password,role) values (?, 'test@example.com','Test','unused','CUSTOMER')", USER);
        jdbc.update("insert into cinemas(id,name) values (105,'Central')");
        jdbc.update("insert into halls(id,name,cinema_id) values (?,'Main',105)", HALL);
        jdbc.update("insert into movies(id,title,duration_minutes) values (106,'Demo',120)");
        jdbc.update("insert into seats(id,hall_id,seat_code,seat_type) values (?,?,'A1','VIP')", SEAT, HALL);
        insertShow(SHOW, start, end);
    }

    @Test
    void create_persistsBookingAndSeatWithMatchingPrices() {
        Long id = book();
        assertThat(jdbc.queryForObject("select status from bookings where id=?", String.class, id))
                .isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForObject("""
                select count(*) from booking_seats s join bookings b on b.id=s.booking_id
                where b.id=? and b.user_id=? and s.showtime_id=? and s.seat_id=?
                and s.released_at is null and s.price=150000 and b.total_price=s.price
                """, Integer.class, id, USER, SHOW, SEAT)).isOne();
        assertThat(bookingSeats.existsByShowtimeIdAndSeat_IdAndReleasedAtIsNull(SHOW, SEAT)).isTrue();
    }

    @Test
    void activeSeat_duplicateInsert_rejectedByPartialIndex() {
        Long id = book();
        assertThatThrownBy(() -> jdbc.update("""
                insert into booking_seats(booking_id,seat_id,showtime_id,price) values(?,?,?,150000)
                """, id, SEAT, SHOW))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_booking_seat_active");
    }

    @Test
    void overlappingShow_inSameHall_rejectedByQueryAndDatabase() {
        var next = end.minusMinutes(1);
        assertThat(showtimes.existsOverlappingShowtime(HALL, next, end.plusHours(2), null)).isTrue();
        assertThatThrownBy(() -> insertShow(107L, next, end.plusHours(2)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("showtime_hall_time_no_overlap");
    }

    @Test
    void adjacentShow_canStartExactlyWhenFirstEnds() {
        assertThat(showtimes.existsOverlappingShowtime(HALL, end, end.plusHours(2), null)).isFalse();
        insertShow(107L, end, end.plusHours(2));
        assertThat(showtimes.existsById(107L)).isTrue();
    }

    @Test
    void update_excludesCurrentShowOnly() {
        assertThat(showtimes.existsOverlappingShowtime(HALL, start, end, SHOW)).isFalse();
        assertThat(showtimes.existsOverlappingShowtime(HALL, start, end, 999L)).isTrue();
    }

    @Test
    void cancel_dirtyChecking_persistsReleaseWithoutSave() {
        Long id = book();
        entityManager.flush();
        entityManager.clear();

        service.cancelBooking(id, USER);
        entityManager.flush();
        entityManager.clear();

        Booking stored = entityManager.find(Booking.class, id);
        assertThat(stored.getStatus()).isEqualTo(Status.CANCELLED);
        assertThat(stored.getBookingSeats()).singleElement().satisfies(seat -> {
            assertThat(seat.getSeat().getId()).isEqualTo(SEAT);
            assertThat(seat.getReleasedAt()).isNotNull();
        });
    }

    @Test
    void cancel_thenRebook_preservesHistory() {
        Long original = book();
        service.cancelBooking(original, USER);
        Long replacement = book();

        assertThat(replacement).isNotEqualTo(original);
        assertThat(jdbc.queryForList("""
                select booking_id from booking_seats where showtime_id=? and seat_id=?
                """, Long.class, SHOW, SEAT)).containsExactlyInAnyOrder(original, replacement);
        assertThat(jdbc.queryForList("""
                select booking_id from booking_seats
                where showtime_id=? and seat_id=? and released_at is null
                """, Long.class, SHOW, SEAT)).containsExactly(replacement);
    }

    @Test
    void bookingApi_loginBookConflictCancelAndRebook() throws Exception {
        // Each HTTP request must commit independently, including after a rejected booking.
        commitFixtures();
        mockMvc.perform(post("/api/v1/auth/register").contentType(APPLICATION_JSON).content("""
                {"email":"%s","password":"demo-password","fullName":"Cinema Customer"}
                """.formatted(customerEmail))).andExpect(status().isCreated());
        String login = mockMvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON).content("""
                {"email":"%s","password":"demo-password"}
                """.formatted(customerEmail)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String authorization = "Bearer " + JsonPath.read(login, "$.accessToken");

        long original = createViaApi(authorization);
        mockMvc.perform(bookingRequest(authorization))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SEAT_ALREADY_BOOKED"));
        mockMvc.perform(patch("/api/v1/bookings/{id}/cancel", original)
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        long replacement = createViaApi(authorization);
        assertThat(replacement).isNotEqualTo(original);
        assertThat(jdbc.queryForList("""
                select id from bookings where showtime_id=? and status='CONFIRMED'
                """, Long.class, SHOW)).containsExactly(replacement);
    }

    private MockHttpServletRequestBuilder bookingRequest(String authorization) {
        return post("/api/v1/bookings").header("Authorization", authorization)
                .contentType(APPLICATION_JSON).content("""
                        {"showtimeId":%d,"seatIds":[%d]}
                        """.formatted(SHOW, SEAT));
    }

    private long createViaApi(String authorization) throws Exception {
        String response = mockMvc.perform(bookingRequest(authorization))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seats[0].seatId").value(SEAT))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(response, "$.id");
        return id.longValue();
    }

    @Test
    void rollback_removesBookingAndSeats() {
        commitFixtures();
        // Fail the child insert after PostgreSQL has generated the parent booking ID.
        jdbc.execute("""
                alter table booking_seats add constraint test_reject_booking_seat
                check (showtime_id <> %d or seat_id <> %d)
                """.formatted(SHOW, SEAT));
        try {
            assertThatThrownBy(this::book)
                    .isInstanceOf(DataIntegrityViolationException.class)
                    .hasStackTraceContaining("test_reject_booking_seat");
            assertThat(jdbc.queryForObject("select count(*) from bookings where showtime_id=?",
                    Integer.class, SHOW)).isZero();
            assertThat(jdbc.queryForObject("select count(*) from booking_seats where showtime_id=?",
                    Integer.class, SHOW)).isZero();
        } finally {
            jdbc.execute("alter table booking_seats drop constraint test_reject_booking_seat");
        }
    }

    @Test
    void concurrentRequests_onlyOneActiveSeatSurvives() throws Exception {
        commitFixtures();
        CyclicBarrier startGate = new CyclicBarrier(2);
        List<String> outcomes = runTwice(() -> {
            meet(startGate);
            try {
                book();
                return "booked";
            } catch (SeatAlreadyBookedException expected) {
                return "occupied";
            }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("booked", "occupied");
        assertThat(jdbc.queryForList("select status from bookings where showtime_id=?", String.class, SHOW))
                .containsExactly("CONFIRMED");
        assertThat(jdbc.queryForList("""
                select seat_id from booking_seats where showtime_id=? and released_at is null
                """, Long.class, SHOW)).containsExactly(SEAT);
    }

    @Test
    void concurrentCancellation_onlyOneVersionUpdateCommits() throws Exception {
        Long id = book();
        commitFixtures();
        Long version = jdbc.queryForObject("select version from bookings where id=?", Long.class, id);
        CyclicBarrier bothLoaded = new CyclicBarrier(2);
        List<String> outcomes = runTwice(() -> {
            try {
                transactions.executeWithoutResult(tx -> {
                    // Each worker must already hold the same version in its own persistence context.
                    Booking booking = entityManager.find(Booking.class, id);
                    assertThat(booking.getVersion()).isEqualTo(version);
                    meet(bothLoaded);
                    service.cancelBooking(id, USER);
                });
                return "cancelled";
            } catch (OptimisticLockingFailureException expected) {
                return "stale";
            }
        });
        assertThat(outcomes).containsExactlyInAnyOrder("cancelled", "stale");
        assertThat(jdbc.queryForObject("""
                select count(*) from bookings b join booking_seats s on s.booking_id=b.id
                where b.id=? and b.status='CANCELLED' and b.version=? and s.released_at is not null
                """, Integer.class, id, version + 1)).isOne();
    }

    @Test
    void editShowtime_waitsForBookingAndRejectsHallChange() throws Exception {
        secondHall = jdbc.queryForObject("insert into halls(name,cinema_id) values ('Side',105) returning id",
                Long.class);
        commitFixtures();
        var change = new ShowtimeCreateDTO(start, end, BigDecimal.valueOf(100000), 106L, secondHall);
        ExecutorService worker = Executors.newSingleThreadExecutor();
        CompletableFuture<Integer> editorPid = new CompletableFuture<>();
        try {
            Future<?> edit = transactions.execute(tx -> {
                book();
                Future<?> pending = worker.submit(() -> transactions.executeWithoutResult(other -> {
                    jdbc.execute("set local lock_timeout = '20s'");
                    editorPid.complete(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                    showtimeService.update(SHOW, change);
                }));
                // Observe the actual PostgreSQL lock before committing the booking transaction.
                await().pollInSameThread().atMost(Duration.ofSeconds(12)).until(() ->
                        editorPid.isDone() && Boolean.TRUE.equals(jdbc.queryForObject(
                                "select pg_backend_pid() = any(pg_blocking_pids(?))",
                                Boolean.class, editorPid.get())));
                return pending;
            });
            assertThatThrownBy(() -> edit.get(15, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(ResourceInUseException.class);
            assertThat(jdbc.queryForObject("""
                    select count(*) from bookings b join showtime st on st.id=b.showtime_id
                    join booking_seats bs on bs.booking_id=b.id join seats s on s.id=bs.seat_id
                    where st.id=? and st.hall_id=? and st.hall_id=s.hall_id and b.status='CONFIRMED'
                    """, Integer.class, SHOW, HALL)).isOne();
        } finally {
            stopWorkers(worker);
        }
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Worker interrupted", ex);
        } catch (BrokenBarrierException | TimeoutException ex) {
            throw new AssertionError("Workers did not reach the barrier", ex);
        }
    }

    private static List<String> runTwice(Callable<String> request) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<String> first = workers.submit(request);
            Future<String> second = workers.submit(request);
            return List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        } finally {
            stopWorkers(workers);
        }
    }

    private static void stopWorkers(ExecutorService workers) throws InterruptedException {
        workers.shutdownNow();
        assertThat(workers.awaitTermination(25, TimeUnit.SECONDS)).isTrue();
    }

    // Worker transactions cannot see the uncommitted @BeforeEach rows.
    private void commitFixtures() {
        TestTransaction.flagForCommit();
        TestTransaction.end();
        fixturesCommitted = true;
    }

    @AfterEach
    void removeCommittedFixtures() {
        if (!fixturesCommitted) {
            return;
        }
        jdbc.update("delete from booking_seats where showtime_id=?", SHOW);
        jdbc.update("delete from bookings where showtime_id=?", SHOW);
        jdbc.update("delete from showtime where id=?", SHOW);
        jdbc.update("delete from seats where id=?", SEAT);
        jdbc.update("delete from halls where id=?", HALL);
        if (secondHall != null) {
            jdbc.update("delete from halls where id=?", secondHall);
        }
        jdbc.update("delete from cinemas where id=105");
        jdbc.update("delete from movies where id=106");
        jdbc.update("delete from users where id=?", USER);
        jdbc.update("delete from refresh_token where user_id in (select id from users where email=?)", customerEmail);
        jdbc.update("delete from users where email=?", customerEmail);
    }

    private Long book() {
        return service.createBooking(USER, new BookingCreateDTO(SHOW, List.of(SEAT))).getId();
    }

    private void insertShow(long id, LocalDateTime from, LocalDateTime to) {
        jdbc.update("""
                insert into showtime(id,hall_id,movie_id,start_time,end_time,price)
                values(?,?,106,?,?,100000)
                """, id, HALL, from, to);
    }
}
