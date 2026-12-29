package com.example.TicketBooking.service;

import com.example.TicketBooking.dto.SeatCreateDTO;
import com.example.TicketBooking.dto.SeatDTO;
import com.example.TicketBooking.entity.Hall;
import com.example.TicketBooking.entity.Seat;
import com.example.TicketBooking.exception.DuplicateResourceException;
import com.example.TicketBooking.exception.ResourceInUseException;
import com.example.TicketBooking.exception.ResourceNotFoundException;
import com.example.TicketBooking.mapper.SeatMapper;
import com.example.TicketBooking.repository.BookingSeatRepository;
import com.example.TicketBooking.repository.HallRepository;
import com.example.TicketBooking.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SeatService {
    private final SeatRepository seatRepository;
    private final HallRepository hallRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final SeatMapper seatMapper;

    @Transactional(readOnly = true)
    public List<SeatDTO> getAll(Long hallId) {
        if (hallId != null) {
            return seatMapper.toDTOList(seatRepository.findByHall_Id(hallId));
        }

        return seatMapper.toDTOList(seatRepository.findAll());
    }

    @Transactional
    public SeatDTO create(SeatCreateDTO seatCreateDTO) {
        Hall hall = hallRepository.findById(seatCreateDTO.getHallId()).orElseThrow(
                () -> new ResourceNotFoundException("Hall not found"));

        if (seatRepository.existsByHall_IdAndSeatCode(seatCreateDTO.getHallId(), seatCreateDTO.getSeatCode())) {
            throw new DuplicateResourceException("Seat code already exists in this hall");
        }

        Seat seat = seatMapper.toEntity(seatCreateDTO);
        seat.setHall(hall);

        Seat saved = seatRepository.save(seat);
        return seatMapper.toDTO(saved);
    }

    @Transactional
    public SeatDTO update(Long id, SeatCreateDTO seatCreateDTO) {
        Hall hall = hallRepository.findById(seatCreateDTO.getHallId()).orElseThrow(
                () -> new ResourceNotFoundException("Hall not found"));

        Seat seat = seatRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException("Seat not found"));

        if (seatRepository.existsByHall_IdAndSeatCodeAndIdNot(
                seatCreateDTO.getHallId(), seatCreateDTO.getSeatCode(), id)) {
            throw new DuplicateResourceException("Seat code already exists in this hall");
        }

        // Tickets display the current seat details, including after cancellation.
        if (bookingSeatRepository.existsBySeat_Id(id)
                && (!Objects.equals(seat.getHall().getId(), seatCreateDTO.getHallId())
                    || !Objects.equals(seat.getSeatCode(), seatCreateDTO.getSeatCode())
                    || seat.getSeatType() != seatCreateDTO.getSeatType())) {
            throw new ResourceInUseException("Cannot change the hall, code or type of a previously booked seat");
        }

        seatMapper.updateEntityFromDTO(seatCreateDTO, seat);
        seat.setHall(hall);

        Seat saved = seatRepository.save(seat);
        return seatMapper.toDTO(saved);
    }

    @Transactional
    public void delete(Long id) {
        seatRepository.findById(id).orElseThrow(
                () -> new ResourceNotFoundException("Seat not found"));

        if (bookingSeatRepository.existsBySeat_Id(id)) {
            throw new ResourceInUseException("Seat still exists in booking seats");
        }

        seatRepository.deleteById(id);
    }
}
