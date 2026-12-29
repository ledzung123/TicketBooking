package com.example.TicketBooking.exception;

import org.springframework.http.HttpStatus;

public class SeatAlreadyBookedException extends AppException {
    public SeatAlreadyBookedException(String seatCode) {
        super("Seat " + seatCode + " has already been booked", "SEAT_ALREADY_BOOKED", HttpStatus.CONFLICT);
    }
}
