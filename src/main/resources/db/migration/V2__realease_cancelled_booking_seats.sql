ALTER TABLE public.booking_seats
    ADD COLUMN released_at timestamptz;

UPDATE public.booking_seats bs
SET released_at = now()
    FROM public.bookings b
WHERE bs.booking_id = b.id
  AND b.status = 'CANCELLED'
  AND bs.released_at IS NULL;

ALTER TABLE public.booking_seats
DROP CONSTRAINT uk3cmmsjia151b8v7shkhrtmmne;

CREATE UNIQUE INDEX uq_booking_seat_active
    ON public.booking_seats (showtime_id, seat_id)
    WHERE released_at IS NULL;