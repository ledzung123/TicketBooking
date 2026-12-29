package com.example.TicketBooking.repository;

import com.example.TicketBooking.dto.ShowtimeDTO;
import com.example.TicketBooking.entity.Showtime;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {
    // Booking and admin writes must agree on the same screening before checking its state.
    @Override
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Showtime> findById(Long id);

    @Query("""
        SELECT CASE WHEN COUNT(s) > 0 THEN true ELSE false END
        FROM Showtime s
        WHERE s.hall.id = :hallId
          AND s.startTime < :endTime
          AND s.endTime > :startTime
          AND (:excludedId IS NULL OR s.id <> :excludedId)
    """)
    boolean existsOverlappingShowtime(@Param("hallId") Long hallId,
                                      @Param("startTime") LocalDateTime startTime,
                                      @Param("endTime") LocalDateTime endTime,
                                      @Param("excludedId") Long excludedId);

    @Query("SELECT s FROM Showtime s JOIN FETCH s.movie JOIN FETCH s.hall")
    List<Showtime> findAllWithMovieAndHall();

    @Query("SELECT s FROM Showtime s JOIN FETCH s.movie JOIN FETCH s.hall WHERE s.id = :showtimeId")
    Optional<Showtime> findByIdWithMovieAndHall(@Param("showtimeId") Long showtime_id);

    boolean existsByHall_Id(Long hallId);

    boolean existsByMovie_Id(Long movieId);

    List<Showtime> findByMovie_idAndStartTimeAfter(Long movieId, LocalDateTime from);

    @Query("SELECT s FROM Showtime s JOIN FETCH s.movie JOIN FETCH s.hall WHERE s.startTime > :from")
    Page<Showtime> findUpComingWithMovieAndHall(@Param("from") LocalDateTime from, Pageable pageable);
}
