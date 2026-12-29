package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.MovieCreateDTO;
import com.example.TicketBooking.dto.MovieSummaryDTO;
import com.example.TicketBooking.dto.MovieResponseDTO;
import com.example.TicketBooking.entity.Genre;
import com.example.TicketBooking.entity.Movie;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.MovieMapper;
import com.example.TicketBooking.repository.GenreRepository;
import com.example.TicketBooking.repository.MovieRepository;
import com.example.TicketBooking.repository.ShowtimeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MovieServiceTest {
    @Mock MovieRepository repository;
    @Mock GenreRepository genreRepository;
    @Mock ShowtimeRepository showtimeRepository;
    @Mock MovieMapper mapper;
    @InjectMocks MovieService service;

    @Test void search_returnsMappedList() {
        Movie movie = new Movie();
        MovieSummaryDTO summary = new MovieSummaryDTO();
        when(repository.findByTitleContainingIgnoreCase("dream")).thenReturn(List.of(movie));
        when(mapper.toSummaryDTO(movie)).thenReturn(summary);

        assertThat(service.searchByTitle("dream")).containsExactly(summary);
        verify(repository).findByTitleContainingIgnoreCase("dream");
    }

    @Test void getDetail_notFound_throws() {
        when(repository.findMovieByIdWithGenres(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMovieDetail(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void getDetail_found_returnsDTOWithGenres() {
        Movie movie = new Movie();
        Genre genre = genre();
        genre.setName("Sci-Fi");
        movie.setGenres(Set.of(genre));
        when(repository.findMovieByIdWithGenres(1L)).thenReturn(Optional.of(movie));

        MovieService realMappingService = new MovieService(repository, genreRepository,
                showtimeRepository, Mappers.getMapper(MovieMapper.class));
        assertThat(realMappingService.getMovieDetail(1L).getGenreNames()).containsExactly("Sci-Fi");
    }

    @Test void update_notFound_throwsAndNeverSaves() {
        MovieCreateDTO request = request();
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
        verifyNoInteractions(genreRepository, mapper);
    }

    @Test void update_found_changesFieldsAndSaves() {
        MovieCreateDTO request = request();
        Genre genre = genre();
        Movie movie = new Movie();
        MovieResponseDTO response = new MovieResponseDTO();
        when(genreRepository.findAllById(Set.of(2L))).thenReturn(List.of(genre));
        when(repository.findById(1L)).thenReturn(Optional.of(movie));
        when(repository.save(movie)).thenReturn(movie);
        when(mapper.toResponseDTO(movie)).thenReturn(response);

        assertThat(service.update(1L, request)).isSameAs(response);
        assertThat(movie.getGenres()).containsExactly(genre);
        verify(mapper).updateEntityFromDTO(request, movie);
        verify(repository).save(movie);
    }

    @Test void delete_notFound_throwsAndNeverDeletes() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_movieHasShowtimes_throwsAndNeverDeletes() {
        Movie movie = new Movie();

        when(repository.findById(1L))
                .thenReturn(Optional.of(movie));

        when(showtimeRepository.existsByMovie_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ResourceInUseException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_notInUse_deletes() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Movie()));

        service.delete(1L);

        verify(repository).deleteById(1L);
    }

    @Test
    void getMoviesPaged_returnsMappedPage() {
        PageRequest pageable = PageRequest.of(2, 5);
        Movie movie = new Movie();
        MovieSummaryDTO summary = new MovieSummaryDTO();
        when(repository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(movie), pageable, 11));
        when(mapper.toSummaryDTO(movie)).thenReturn(summary);

        Page<MovieSummaryDTO> result = service.getMoviesPaged(pageable);

        assertThat(result.getContent()).containsExactly(summary);
        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(11);
        assertThat(result.getTotalPages()).isEqualTo(3);
    }

    @Test
    void search_noMatch_returnsEmptyList() {
        when(repository.findByTitleContainingIgnoreCase("unknown")).thenReturn(List.of());

        assertThat(service.searchByTitle("unknown")).isEmpty();
        verify(repository).findByTitleContainingIgnoreCase("unknown");
        verifyNoInteractions(mapper);
    }

    @Test
    void create_someGenreIdsMissing_throwsAndNeverSaves() {
        MovieCreateDTO request = request();
        request.setGenreIds(List.of(2L, 99L));
        when(genreRepository.findAllById(Set.of(2L, 99L))).thenReturn(List.of(genre()));

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("One or more genres were not found");
        verifyNoInteractions(mapper);
        verify(repository, never()).save(any());
    }

    @Test
    void create_valid_resolvesDistinctGenresAndSaves() {
        MovieCreateDTO request = request();
        request.setGenreIds(List.of(2L, 3L, 2L));
        Genre first = genre();
        Genre second = new Genre();
        second.setId(3L);
        Movie movie = new Movie();
        Movie saved = new Movie();
        MovieResponseDTO response = new MovieResponseDTO();
        when(genreRepository.findAllById(Set.of(2L, 3L))).thenReturn(List.of(first, second));
        when(mapper.toEntity(request)).thenReturn(movie);
        when(repository.save(movie)).thenReturn(saved);
        when(mapper.toResponseDTO(saved)).thenReturn(response);

        assertThat(service.create(request)).isSameAs(response);
        assertThat(movie.getGenres()).containsExactlyInAnyOrder(first, second);
        verify(repository).save(movie);
    }

    @Test
    void update_someGenreIdsMissing_throwsAndNeverSaves() {
        MovieCreateDTO request = request();
        request.setGenreIds(List.of(2L, 99L));
        Movie movie = new Movie();
        Genre original = genre();
        movie.setGenres(Set.of(original));
        when(repository.findById(1L)).thenReturn(Optional.of(movie));
        when(genreRepository.findAllById(Set.of(2L, 99L))).thenReturn(List.of(original));

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("One or more genres were not found");
        assertThat(movie.getGenres()).containsExactly(original);
        verifyNoInteractions(mapper);
        verify(repository, never()).save(any());
    }

    private MovieCreateDTO request() {
        return MovieCreateDTO.builder().title("Inception").durationMinutes(148).genreIds(List.of(2L)).build();
    }

    private Genre genre() { Genre genre = new Genre(); genre.setId(2L); return genre; }
}
