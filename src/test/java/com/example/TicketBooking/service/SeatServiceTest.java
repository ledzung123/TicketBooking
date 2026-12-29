package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.SeatCreateDTO;
import com.example.TicketBooking.dto.SeatDTO;
import com.example.TicketBooking.entity.Hall;
import com.example.TicketBooking.entity.Seat;
import com.example.TicketBooking.entity.SeatType;
import com.example.TicketBooking.exception.DuplicateResourceException;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.SeatMapper;
import com.example.TicketBooking.repository.BookingSeatRepository;
import com.example.TicketBooking.repository.HallRepository;
import com.example.TicketBooking.repository.SeatRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatServiceTest {
    @Mock SeatRepository repository;
    @Mock HallRepository hallRepository;
    @Mock BookingSeatRepository bookingSeatRepository;
    @Mock SeatMapper mapper;
    @InjectMocks SeatService service;

    @Test void getAll_noFilter_callsFindAll() {
        Seat seat = new Seat();
        SeatDTO dto = new SeatDTO();
        when(repository.findAll()).thenReturn(List.of(seat));
        when(mapper.toDTOList(List.of(seat))).thenReturn(List.of(dto));

        assertThat(service.getAll(null)).containsExactly(dto);
        verify(repository).findAll();
        verify(repository, never()).findByHall_Id(anyLong());
    }

    @Test void getAll_withHallId_callsFindByHallId() {
        Seat seat = new Seat();
        SeatDTO dto = new SeatDTO();
        when(repository.findByHall_Id(2L)).thenReturn(List.of(seat));
        when(mapper.toDTOList(List.of(seat))).thenReturn(List.of(dto));

        assertThat(service.getAll(2L)).containsExactly(dto);
        verify(repository).findByHall_Id(2L);
        verify(repository, never()).findAll();
    }

    @Test void create_hallNotFound_throwsAndNeverSaves() {
        when(hallRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request())).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Hall not found");
        verify(repository, never()).save(any());
    }

    @Test void create_valid_savesAndReturnsDTO() {
        SeatCreateDTO request = request();
        Hall hall = new Hall();
        Seat seat = new Seat();
        SeatDTO response = new SeatDTO();

        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall));
        when(repository.existsByHall_IdAndSeatCode(2L, "A1")).thenReturn(false);
        when(mapper.toEntity(request)).thenReturn(seat);
        when(repository.save(seat)).thenReturn(seat);
        when(mapper.toDTO(seat)).thenReturn(response);

        assertThat(service.create(request)).isSameAs(response);
        assertThat(seat.getHall()).isSameAs(hall);
        verify(repository).save(seat);
    }

    @Test void update_notFound_throwsAndNeverSaves() {
        when(hallRepository.findById(2L)).thenReturn(Optional.of(new Hall()));
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(99L, request())).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Seat not found");
        verify(repository, never()).save(any());
    }

    @Test void update_found_changesFieldsAndSaves() {
        Seat seat = new Seat();
        Hall hall = new Hall();
        SeatCreateDTO request = request();
        SeatDTO response = new SeatDTO();
        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall));
        when(repository.findById(1L)).thenReturn(Optional.of(seat));
        when(repository.existsByHall_IdAndSeatCodeAndIdNot(2L, "A1", 1L)).thenReturn(false);
        when(repository.save(seat)).thenReturn(seat);
        when(mapper.toDTO(seat)).thenReturn(response);

        assertThat(service.update(1L, request)).isSameAs(response);
        assertThat(seat.getHall()).isSameAs(hall);
        verify(mapper).updateEntityFromDTO(request, seat);
        verify(repository).save(seat);
    }

    @ParameterizedTest
    @CsvSource({"3, A1, STANDARD", "2, B1, STANDARD", "2, A1, VIP"})
    void update_previouslyBookedSeat_rejectsChanges(long hallId, String code, SeatType type) {
        Hall oldHall = new Hall();
        oldHall.setId(hallId);
        Seat seat = new Seat();
        seat.setHall(oldHall);
        seat.setSeatCode(code);
        seat.setSeatType(type);
        when(hallRepository.findById(2L)).thenReturn(Optional.of(new Hall()));
        when(repository.findById(1L)).thenReturn(Optional.of(seat));
        when(bookingSeatRepository.existsBySeat_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request()))
                .isInstanceOf(ResourceInUseException.class);
        verifyNoInteractions(mapper);
        verify(repository, never()).save(any());
    }

    @Test void delete_notFound_throwsAndNeverDeletes() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(99L)).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Seat not found");
        verifyNoInteractions(bookingSeatRepository);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_seatInBookings_throwsAndNeverDeletes() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Seat()));
        when(bookingSeatRepository.existsBySeat_Id(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L)).isInstanceOf(ResourceInUseException.class);
        verify(repository, never()).deleteById(anyLong());
    }

    @Test void delete_notInUse_deletes() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Seat()));
        when(bookingSeatRepository.existsBySeat_Id(1L)).thenReturn(false);
        service.delete(1L);

        verify(repository).deleteById(1L);
    }

    private SeatCreateDTO request() {
        return new SeatCreateDTO("A1", SeatType.STANDARD, 2L);
    }

    @Test
    void create_duplicateSeatCodeInHall_throwsAndNeverSaves() {
        SeatCreateDTO request = request();
        Hall hall = new Hall();

        when(hallRepository.findById(2L)).thenReturn(Optional.of(hall));

        when(repository.existsByHall_IdAndSeatCode(2L, "A1")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Seat code already exists in this hall");

        verify(repository, never()).save(any());
        verifyNoInteractions(mapper);
    }

    @Test
    void update_hallNotFound_throwsAndNeverSaves() {
        when(hallRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(1L, request()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Hall not found");

        verify(repository, never()).save(any());
        verify(mapper, never()).updateEntityFromDTO(any(), any());
        verify(repository, never())
                .existsByHall_IdAndSeatCodeAndIdNot(anyLong(), anyString(), anyLong());
        verify(repository, never()).findById(anyLong());
    }

    @Test
    void update_duplicateSeatCodeInHall_throwsAndNeverSaves() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Seat()));
        when(hallRepository.findById(2L)).thenReturn(Optional.of(new Hall()));
        when(repository.existsByHall_IdAndSeatCodeAndIdNot(2L, "A1", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, request()))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessage("Seat code already exists in this hall");

        verify(repository, never()).save(any());
        verify(mapper, never()).updateEntityFromDTO(any(), any());
    }
}
