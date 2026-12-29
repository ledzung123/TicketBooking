package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.GenreDTO;
import com.example.TicketBooking.entity.Genre;
import com.example.TicketBooking.exception.DuplicateResourceException;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.GenreMapper;
import com.example.TicketBooking.repository.GenreRepository;
import com.example.TicketBooking.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class) // Turn on Mockito
@DisplayName("Unit test GenreService")
public class GenreServiceTest {
    @Mock
    private GenreRepository genreRepository;

    @Mock
    private MovieRepository movieRepository;

    @Mock
    private GenreMapper genreMapper;

    @InjectMocks
    private GenreService genreService;

    @Captor
    private ArgumentCaptor<Genre> genreArgumentCaptor;

    private Genre sampleGenre;      // Entity giả lập ĐÃ CÓ trong DB
    private GenreDTO sampleDTO;

    @BeforeEach
    void setUp() {
        sampleDTO = new GenreDTO();
        sampleDTO.setName("Action");

        sampleGenre = new Genre();
        sampleGenre.setId(1L);
        sampleGenre.setName("Action");
    }

    @Test
    void create_nameNotExists_savesGenre() {
        Genre newGenre = new Genre();
        newGenre.setName("Action");

        GenreDTO expectedDTO = new GenreDTO();
        expectedDTO.setId(1L);
        expectedDTO.setName("Action");

        when(genreRepository.existsByName("Action")).thenReturn(false);
        when(genreRepository.save(any(Genre.class))).thenReturn(sampleGenre);
        when(genreMapper.toDTO(sampleGenre)).thenReturn(expectedDTO);
        when(genreMapper.toEntity(sampleDTO)).thenReturn(newGenre);

        GenreDTO genreDTO = genreService.create(sampleDTO);

        assertThat(genreDTO).isNotNull();
        assertThat(genreDTO.getId()).isEqualTo(1L);
        assertThat(genreDTO.getName()).isEqualTo("Action");

        verify(genreRepository).save(genreArgumentCaptor.capture());
        assertThat(genreArgumentCaptor.getValue().getId()).isNull();
        assertThat(genreArgumentCaptor.getValue().getName()).isEqualTo("Action");
    }

    @Test
    void create_duplicateName_throwsAndNeverSaves() {

        when(genreRepository.existsByName("Action")).thenReturn(true);

        assertThatThrownBy(() -> genreService.create(sampleDTO)).isInstanceOf(DuplicateResourceException.class);


        verify(genreRepository, never()).save(any(Genre.class));
    }

    @Test
    void update_notFound_throwsAndNeverSaves() {
        GenreDTO updatedDTO = new GenreDTO();
        updatedDTO.setName("Horror");

        when(genreRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> genreService.update(99L, updatedDTO))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Genre not found");

        verify(genreRepository, never()).save(any(Genre.class));
    }

    @Test
    void update_found_changesNameAndSaves() {
        GenreDTO updatedDTO = new GenreDTO();
        updatedDTO.setName("Horror");

        GenreDTO expectedUpdatedDTO = new GenreDTO();
        expectedUpdatedDTO.setName("Horror");
        expectedUpdatedDTO.setId(1L);

        when(genreRepository.findById(1L)).thenReturn(Optional.of(sampleGenre));
        when(genreRepository.save(any(Genre.class))).thenReturn(sampleGenre);
        when(genreMapper.toDTO(sampleGenre)).thenReturn(expectedUpdatedDTO);

        GenreDTO result = genreService.update(1L, updatedDTO);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getName()).isEqualTo("Horror");
        verify(genreRepository).save(genreArgumentCaptor.capture());
        assertThat(genreArgumentCaptor.getValue().getName()).isEqualTo("Horror");
        assertThat(genreArgumentCaptor.getValue().getId()).isEqualTo(1L);
    }

    @Test
    void update_duplicateName_throwsAndNeverSaves() {
        GenreDTO updatedDTO = new GenreDTO();
        updatedDTO.setName("Horror");

        when(genreRepository.findById(1L)).thenReturn(Optional.of(sampleGenre));
        when(genreRepository.existsByName("Horror")).thenReturn(true);

        assertThatThrownBy(() -> genreService.update(1L, updatedDTO))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Genre name already exists");

        assertThat(sampleGenre.getName()).isEqualTo("Action");
        verify(genreRepository, never()).save(any(Genre.class));
    }

    @Test
    void update_sameName_doesNotTreatItselfAsDuplicate() {
        when(genreRepository.findById(1L)).thenReturn(Optional.of(sampleGenre));
        when(genreRepository.save(sampleGenre)).thenReturn(sampleGenre);

        genreService.update(1L, sampleDTO);

        verify(genreRepository, never()).existsByName(anyString());
        verify(genreRepository).save(sampleGenre);
    }

    @Test
    void delete_genreInUse_throwsAndNeverDeletes() {
        when(movieRepository.existsByGenres_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> genreService.delete(1L)).isInstanceOf(ResourceInUseException.class);

        verify(genreRepository, never()).deleteById(anyLong());
    }

    @Test
    void delete_notFound_throwsAndNeverDeletes() {
        when(genreRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> genreService.delete(99L))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(genreRepository, never()).deleteById(anyLong());
    }

    @Test
    void delete_notInUse_deletes() {
        // given
        when(genreRepository.findById(1L)).thenReturn(Optional.of(sampleGenre));
        when(movieRepository.existsByGenres_Id(1L)).thenReturn(false);

        // when
        genreService.delete(1L);

        // then
        verify(genreRepository).deleteById(1L);
    }

    @Test
    void getAll_returnsMappedList() {
        Genre genre2 = new Genre();
        genre2.setId(2L);
        genre2.setName("Horror");

        GenreDTO genreDTO1 = new GenreDTO();
        genreDTO1.setId(1L);
        genreDTO1.setName("Action");

        GenreDTO genreDTO2 = new GenreDTO();
        genreDTO2.setId(2L);
        genreDTO2.setName("Horror");

        when(genreRepository.findAll()).thenReturn(List.of(sampleGenre, genre2));
        when(genreMapper.toDTOList(List.of(sampleGenre, genre2))).thenReturn(List.of(genreDTO1, genreDTO2));

        List<GenreDTO> result = genreService.getAll();

        assertThat(result).isNotNull();
        assertThat(result).hasSize(2);
        assertThat(result).extracting(GenreDTO::getId).containsExactly(1L, 2L);
        assertThat(result).extracting(GenreDTO::getName).containsExactly("Action", "Horror");
        verify(genreMapper).toDTOList(List.of(sampleGenre, genre2));
    }
}
