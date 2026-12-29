package com.example.TicketBooking.exception;

import org.springframework.http.HttpStatus;

public class ShowtimeConflictException extends AppException {
    public ShowtimeConflictException() {
        super("Hall already has a showtime in this time range", "SHOWTIME_CONFLICT", HttpStatus.CONFLICT);
    }
}
