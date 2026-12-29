package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.ShowtimeCreateDTO;
import com.example.TicketBooking.dto.ShowtimeDTO;
import com.example.TicketBooking.entity.Hall;
import com.example.TicketBooking.entity.Movie;
import com.example.TicketBooking.entity.Showtime;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.ShowtimeMapper;
import com.example.TicketBooking.repository.BookingRepository;
import com.example.TicketBooking.repository.HallRepository;
import com.example.TicketBooking.repository.MovieRepository;
import com.example.TicketBooking.repository.ShowtimeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ShowtimeConflictException;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class ShowtimeServiceTest {
    @Mock ShowtimeRepository repository;
    @Mock BookingRepository bookingRepository;
    @Mock MovieRepository movieRepository;
    @Mock HallRepository hallRepository;
    @Mock ShowtimeMapper mapper;
    @InjectMocks ShowtimeService service;

    @Test void create_movieNotFound_throwsAndNeverTouchesHall() {
        when(movieRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(hallRepository);
        verify(repository, never()).save(any());
    }

    @Test void create_hallNotFound_throwsAndNeverSaves() {
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie()));
        when(hallRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test void create_valid_savesAndReturnsDTO() {
        ShowtimeCreateDTO request = request();
        Movie movie = movie();
        Hall hall = hall();
        Showtime showtime = new Showtime();
        ShowtimeDTO response = new ShowtimeDTO();
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall));
        when(mapper.toEntity(request)).thenReturn(showtime);
        when(repository.save(showtime)).thenReturn(showtime);
        when(mapper.toDTO(showtime)).thenReturn(response);

        assertThat(service.create(request)).isSameAs(response);
        assertThat(showtime.getMovie()).isSameAs(movie);
        assertThat(showtime.getHall()).isSameAs(hall);
        verify(repository).existsOverlappingShowtime(2L, request.getStartTime(), request.getEndTime(), null);
        verify(repository).save(showtime);
    }

    @Test void update_notFound_throwsAndNeverSaves() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request())).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test void update_unchangedScreening_skipsBookingCheckAndSaves() {
        ShowtimeCreateDTO request = request();
        Movie resolvedMovie = movie();
        Hall resolvedHall = hall();
        Movie oldMovie = movie();
        Hall oldHall = hall();

        Showtime showtime = new Showtime();
        showtime.setMovie(oldMovie);
        showtime.setHall(oldHall);
        showtime.setStartTime(request.getStartTime());
        showtime.setEndTime(request.getEndTime());
        ShowtimeDTO response = new ShowtimeDTO();
        when(movieRepository.findById(1L)).thenReturn(Optional.of(resolvedMovie));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(resolvedHall));
        when(repository.findById(3L)).thenReturn(Optional.of(showtime));
        when(repository.save(showtime)).thenReturn(showtime);
        when(mapper.toDTO(showtime)).thenReturn(response);

        assertThat(service.update(3L, request)).isSameAs(response);
        verifyNoInteractions(bookingRepository);
        verify(mapper).updateEntityFromDTO(request, showtime);
        verify(repository).existsOverlappingShowtime(2L, request.getStartTime(), request.getEndTime(), 3L);
        verify(repository).save(showtime);
    }

    @Test void delete_notFound_throwsAndNeverDeletes() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).deleteById(anyLong());
        verifyNoInteractions(bookingRepository);
    }

    @Test void delete_found_deletes() {
        when(repository.findById(3L)).thenReturn(Optional.of(new Showtime()));
        when(bookingRepository.existsByShowtime_Id(3L)).thenReturn(false);

        service.delete(3L);

        verify(repository).deleteById(3L);
    }

    private ShowtimeCreateDTO request() {
        return ShowtimeCreateDTO.builder().movieId(1L).hallId(2L)
                .startTime(LocalDateTime.of(2030, 1, 1, 19, 0))
                .endTime(LocalDateTime.of(2030, 1, 1, 21, 0)).build();
    }

    private Movie movie() { Movie movie = new Movie(); movie.setId(1L); return movie; }
    private Hall hall() { Hall hall = new Hall(); hall.setId(2L); return hall; }

    @Test
    void getUpcoming_returnsMappedPage() {
        Pageable pageable = PageRequest.of(2, 5);

        Showtime showtime = new Showtime();
        showtime.setId(10L);

        ShowtimeDTO dto = new ShowtimeDTO();
        dto.setId(10L);

        List<Showtime> showtimes = List.of(showtime);
        Page<Showtime> page = new PageImpl<>(showtimes, pageable, 11);

        when(repository.findUpComingWithMovieAndHall(any(LocalDateTime.class), eq(pageable)))
                .thenReturn(page);
        when(mapper.toDTO(showtime)).thenReturn(dto);

        LocalDateTime before = LocalDateTime.now();
        Page<ShowtimeDTO> result = service.getUpcoming(pageable);
        LocalDateTime after = LocalDateTime.now();

        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(11);
        assertThat(result.getTotalPages()).isEqualTo(3);
        assertThat(result.getContent()).extracting(ShowtimeDTO::getId).containsExactly(10L);

        ArgumentCaptor<LocalDateTime> timeCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(repository).findUpComingWithMovieAndHall(timeCaptor.capture(), eq(pageable));
        assertThat(timeCaptor.getValue()).isBetween(before, after);
    }

    @Test
    void getUpcomingByMovie_withMovieId_queriesAndMaps() {
        Showtime showtime = new Showtime();
        showtime.setId(10L);

        ShowtimeDTO dto = new ShowtimeDTO();
        dto.setId(10L);

        List<Showtime> showtimes = List.of(showtime);

        when(repository.findByMovie_idAndStartTimeAfter(eq(1L), any(LocalDateTime.class)))
                .thenReturn(showtimes);
        when(mapper.toDTOList(showtimes)).thenReturn(List.of(dto));

        List<ShowtimeDTO> result = service.getUpcomingByMovie(1L);

        assertThat(result).extracting(ShowtimeDTO::getId).containsExactly(10L);
        verify(repository).findByMovie_idAndStartTimeAfter(eq(1L), any(LocalDateTime.class));
    }

    @Test
    void getUpcomingByMovie_nullMovieId_returnsEmptyWithoutQuery() {
        List<ShowtimeDTO> result = service.getUpcomingByMovie(null);

        assertThat(result).isEmpty();
        verifyNoInteractions(repository, mapper);
    }

    @Test
    void create_overlappingInSameHall_throwsShowtimeConflictException() {
        ShowtimeCreateDTO request = request();

        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie()));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall()));
        when(repository.existsOverlappingShowtime(
                2L, request.getStartTime(), request.getEndTime(), null)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ShowtimeConflictException.class);

        verify(repository, never()).save(any());
        verifyNoInteractions(mapper);
    }

    @Test
    void update_overlappingInSameHall_throwsShowtimeConflictException() {
        ShowtimeCreateDTO request = request();

        Showtime showtime = new Showtime();
        showtime.setMovie(movie());
        showtime.setHall(hall());
        showtime.setStartTime(request.getStartTime().minusHours(3));
        showtime.setEndTime(request.getEndTime().minusHours(3));

        when(bookingRepository.existsByShowtime_Id(3L))
                .thenReturn(false);

        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie()));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall()));
        when(repository.findById(3L)).thenReturn(Optional.of(showtime));
        when(repository.existsOverlappingShowtime(
                2L, request.getStartTime(), request.getEndTime(), 3L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(3L, request))
                .isInstanceOf(ShowtimeConflictException.class);

        verify(repository, never()).save(any());
        verify(bookingRepository).existsByShowtime_Id(3L);
        verify(mapper, never()).updateEntityFromDTO(any(), any());
    }

    @Test
    void update_priceOnly_savesNewPriceWithoutCheckingBookings() {
        ShowtimeCreateDTO request = request();
        request.setPrice(new BigDecimal("100000"));
        Showtime showtime = new Showtime();
        showtime.setMovie(movie());
        showtime.setHall(hall());
        showtime.setStartTime(request.getStartTime());
        showtime.setEndTime(request.getEndTime());
        showtime.setPrice(new BigDecimal("80000"));
        when(repository.findById(3L)).thenReturn(Optional.of(showtime));
        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie()));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall()));
        when(repository.save(showtime)).thenReturn(showtime);
        ShowtimeService realMappingService = new ShowtimeService(repository, bookingRepository,
                movieRepository, hallRepository, Mappers.getMapper(ShowtimeMapper.class));

        ShowtimeDTO result = realMappingService.update(3L, request);

        assertThat(showtime.getPrice()).isEqualByComparingTo("100000");
        assertThat(result.getPrice()).isEqualByComparingTo("100000");
        verify(repository).save(showtime);
        verifyNoInteractions(bookingRepository);
    }

    // Each row changes exactly one field compared with the requested screening.
    @ParameterizedTest(name = "Booked screening rejects a change to {0}")
    @CsvSource({
            "movie,     9, 2,  0, 0",
            "hall,      1, 9,  0, 0",
            "startTime, 1, 2, -1, 0",
            "endTime,   1, 2,  0, 1"
    })
    void update_bookedScreeningChanged_throwsResourceInUseException(
            String field, long movieId, long hallId, int startOffset, int endOffset) {
        ShowtimeCreateDTO request = request();
        Showtime showtime = new Showtime();
        showtime.setMovie(movie());
        showtime.getMovie().setId(movieId);
        showtime.setHall(hall());
        showtime.getHall().setId(hallId);
        showtime.setStartTime(request.getStartTime().plusHours(startOffset));
        showtime.setEndTime(request.getEndTime().plusHours(endOffset));

        when(movieRepository.findById(1L)).thenReturn(Optional.of(movie()));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall()));
        when(repository.findById(3L)).thenReturn(Optional.of(showtime));
        when(bookingRepository.existsByShowtime_Id(3L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(3L, request))
                .isInstanceOf(ResourceInUseException.class)
                .hasMessageContaining("bookings");

        verify(repository, never()).save(any());
        verify(repository, never()).existsOverlappingShowtime(any(), any(), any(), any());
        verify(mapper, never()).updateEntityFromDTO(any(), any());
    }

    @Test
    void delete_showtimeHasBookings_throwsAndNeverDeletes() {
        when(repository.findById(3L)).thenReturn(Optional.of(new Showtime()));
        when(bookingRepository.existsByShowtime_Id(3L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(3L))
                .isInstanceOf(ResourceInUseException.class);

        verify(repository, never()).deleteById(anyLong());
    }
}
