package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.HallCreateDTO;
import com.example.TicketBooking.dto.HallDTO;
import com.example.TicketBooking.entity.Cinema;
import com.example.TicketBooking.entity.Hall;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.HallMapper;
import com.example.TicketBooking.repository.CinemaRepository;
import com.example.TicketBooking.repository.HallRepository;
import com.example.TicketBooking.repository.ShowtimeRepository;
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
class HallServiceTest {
    @Mock HallRepository repository;
    @Mock CinemaRepository cinemaRepository;
    @Mock ShowtimeRepository showtimeRepository;
    @Mock HallMapper mapper;
    @InjectMocks HallService service;

    @Test void create_cinemaNotFound_throwsAndNeverSaves() {
        HallCreateDTO request = request();
        when(cinemaRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test void create_valid_savesAndReturnsDTO() {
        HallCreateDTO request = request();
        Cinema cinema = new Cinema();
        cinema.setId(2L);
        Hall hall = new Hall();
        HallDTO response = new HallDTO();
        when(cinemaRepository.findById(2L)).thenReturn(Optional.of(cinema));
        when(mapper.toEntity(request)).thenReturn(hall);
        when(repository.save(hall)).thenReturn(hall);
        when(mapper.toDTO(hall)).thenReturn(response);

        assertThat(service.create(request)).isSameAs(response);
        assertThat(hall.getCinema()).isSameAs(cinema);
        verify(repository).save(hall);
    }

    @Test void update_notFound_throwsAndNeverSaves() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request())).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test void update_found_mapsSetsCinemaAndSaves() {
        Hall hall = new Hall();
        Cinema cinema = new Cinema();
        HallCreateDTO request = request();
        HallDTO response = new HallDTO();
        when(repository.findById(1L)).thenReturn(Optional.of(hall));
        when(cinemaRepository.findById(2L)).thenReturn(Optional.of(cinema));
        when(repository.save(hall)).thenReturn(hall);
        when(mapper.toDTO(hall)).thenReturn(response);

        assertThat(service.update(1L, request)).isSameAs(response);
        assertThat(hall.getCinema()).isSameAs(cinema);
        verify(mapper).updateEntityFromDTO(request, hall);
        verify(repository).save(hall);
    }

    @Test void delete_notFound_throwsAndNeverDeletes() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_hallInUse_throwsAndNeverDeletes() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Hall()));
        when(showtimeRepository.existsByHall_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ResourceInUseException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_notInUse_deletes() {
        when(showtimeRepository.existsByHall_Id(1L)).thenReturn(false);
        when(repository.findById(1L)).thenReturn(Optional.of(new Hall()));

        service.delete(1L);

        verify(repository).deleteById(1L);
    }

    private HallCreateDTO request() {
        return new HallCreateDTO("Hall 1", 2L);
    }

    @Test void getAll_noFilter_callsFindAll() {
        Hall hall = new Hall();
        HallDTO dto = new HallDTO();
        when(repository.findAll()).thenReturn(List.of(hall));
        when(mapper.toDTOList(List.of(hall))).thenReturn(List.of(dto));

        List<HallDTO> result = service.getAll(null);

        assertThat(result).hasSize(1);
        assertThat(result).containsExactly(dto);
        verify(repository).findAll();
        verify(repository, never()).findByCinema_Id(any());
    }

    @Test void getAll_withCinemaId_callsFindByCinemaId() {
        Hall hall = new Hall();
        HallDTO hallDTO = new HallDTO();

        when(repository.findByCinema_Id(2L)).thenReturn(List.of(hall));
        when(mapper.toDTOList(List.of(hall))).thenReturn(List.of(hallDTO));

        List<HallDTO> result = service.getAll(2L);

        assertThat(result).containsExactly(hallDTO);
        verify(repository).findByCinema_Id(2L);
        verify(repository, never()).findAll();
    }

    @Test void update_cinemaNotFound_throwsAndNeverSaves() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Hall()));
        when(cinemaRepository.findById(2L)).thenReturn(Optional.empty());


        assertThatThrownBy(() -> service.update(1L, request())).isInstanceOf(ResourceNotFoundException.class);

        verify(repository, never()).save(any(Hall.class));
        verify(mapper, never()).updateEntityFromDTO(any(), any());
    }
}
