package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.MovieCreateDTO;
import com.example.TicketBooking.dto.MovieResponseDTO;
import com.example.TicketBooking.dto.MovieSummaryDTO;
import com.example.TicketBooking.entity.Genre;
import com.example.TicketBooking.entity.Movie;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.MovieMapper;
import com.example.TicketBooking.repository.GenreRepository;
import com.example.TicketBooking.repository.MovieRepository;
import com.example.TicketBooking.repository.ShowtimeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MovieService {
    private final MovieRepository movieRepository;
    private final GenreRepository genreRepository;
    private final ShowtimeRepository showtimeRepository;
    private final MovieMapper movieMapper;

    @Transactional(readOnly = true)
    public Page<MovieSummaryDTO> getMoviesPaged(Pageable pageable) {
        return movieRepository.findAll(pageable).map(movieMapper::toSummaryDTO);
    }

    @Transactional(readOnly = true)
    public MovieResponseDTO getMovieDetail(Long id) {
        Movie movie = movieRepository.findMovieByIdWithGenres(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

        return movieMapper.toResponseDTO(movie);
    }

    @Transactional(readOnly = true)
    public List<MovieSummaryDTO> searchByTitle(String keyword) {
        return movieRepository.findByTitleContainingIgnoreCase(keyword)
                .stream()
                .map(movieMapper::toSummaryDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public MovieResponseDTO create(MovieCreateDTO movieCreateDTO) {
        Set<Genre> genres = findAllRequestedGenres(movieCreateDTO);
        Movie movie = movieMapper.toEntity(movieCreateDTO);
        movie.setGenres(genres);
        Movie saved = movieRepository.save(movie);
        return movieMapper.toResponseDTO(saved);
    }

    @Transactional
    public MovieResponseDTO update(Long id, MovieCreateDTO movieCreateDTO) {
        Movie movie = movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

        Set<Genre> genres = findAllRequestedGenres(movieCreateDTO);

        movieMapper.updateEntityFromDTO(movieCreateDTO, movie);
        movie.setGenres(genres);

        Movie saved = movieRepository.save(movie);
        return movieMapper.toResponseDTO(saved);
    }

    private Set<Genre> findAllRequestedGenres(MovieCreateDTO request) {
        Set<Long> requestedIds = new HashSet<>(request.getGenreIds());
        Set<Genre> genres = new HashSet<>(genreRepository.findAllById(requestedIds));
        if (genres.size() != requestedIds.size()) {
            throw new ResourceNotFoundException("One or more genres were not found");
        }
        return genres;
    }

    @Transactional
    public void delete(Long id) {
        movieRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

        if (showtimeRepository.existsByMovie_Id(id)) {
            throw new ResourceInUseException("Movie is still used by showtimes");
        }

        movieRepository.deleteById(id);
    }
}