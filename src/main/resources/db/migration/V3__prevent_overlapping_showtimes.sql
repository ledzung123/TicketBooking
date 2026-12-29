-- GiST provides equality for hall IDs alongside overlap checks for time ranges.
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- [) allows the next showtime to start exactly when the previous one ends.
ALTER TABLE public.showtime
    ADD CONSTRAINT showtime_hall_time_no_overlap
    EXCLUDE USING gist (
        hall_id WITH =,
        tsrange(start_time, end_time, '[)') WITH &&
    );
