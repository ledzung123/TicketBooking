package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.CinemaDTO;
import com.example.TicketBooking.entity.Cinema;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.CinemaMapper;
import com.example.TicketBooking.repository.CinemaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CinemaServiceTest {
    @Mock CinemaRepository repository;
    @Mock CinemaMapper mapper;
    @InjectMocks CinemaService service;

    @Test void getAll_returnsMappedList() {
        Cinema cinema = new Cinema();
        CinemaDTO dto = new CinemaDTO();
        when(repository.findAll()).thenReturn(List.of(cinema));
        when(mapper.toDTOList(List.of(cinema))).thenReturn(List.of(dto));

        assertThat(service.getAllCinemas()).containsExactly(dto);
        verify(mapper).toDTOList(List.of(cinema));
    }

    @Test void create_valid_savesAndReturnsDTO() {
        CinemaDTO request = new CinemaDTO();
        request.setName("Central");
        Cinema newCinema = new Cinema();
        newCinema.setName("Central");
        Cinema saved = new Cinema();
        saved.setId(1L);
        saved.setName("Central");
        CinemaDTO response = new CinemaDTO();
        response.setId(1L);
        when(mapper.toEntity(request)).thenReturn(newCinema);
        when(repository.save(newCinema)).thenReturn(saved);
        when(mapper.toDTO(saved)).thenReturn(response);

        assertThat(service.create(request)).isSameAs(response);
        verify(repository).save(newCinema);
    }

    @Test void update_notFound_throwsAndNeverSaves() {
        CinemaDTO request = new CinemaDTO();
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test void update_found_changesFieldsAndSaves() {
        Cinema cinema = new Cinema();
        cinema.setId(1L);
        CinemaDTO request = new CinemaDTO();
        CinemaDTO response = new CinemaDTO();
        when(repository.findById(1L)).thenReturn(Optional.of(cinema));
        when(repository.save(cinema)).thenReturn(cinema);
        when(mapper.toDTO(cinema)).thenReturn(response);

        assertThat(service.update(1L, request)).isSameAs(response);
        verify(mapper).updateEntityFromDTO(request, cinema);
        verify(repository).save(cinema);
    }

    @Test void delete_notFound_throwsAndNeverDeletes() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_found_deletes() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Cinema()));

        service.delete(1L);

        verify(repository).deleteById(1L);
    }
}
