package com.example.TicketBooking.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("prod")
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoCatalog implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        replenish();
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @Transactional
    public void replenish() {
        // Serialize startup and scheduled runs across replicas.
        jdbc.execute("SELECT pg_advisory_xact_lock(731041)");
        jdbc.execute("""
                DO $demo$
                DECLARE
                    cinema_key bigint;
                    hall_key bigint;
                    movie_key bigint;
                    genre_key bigint;
                BEGIN
                    SELECT id INTO cinema_key FROM cinemas
                    WHERE name = 'TicketBooking Demo' AND created_by = 'demo-seed';
                    IF cinema_key IS NULL THEN
                        -- Never populate an existing catalog.
                        IF EXISTS (SELECT FROM cinemas) OR EXISTS (SELECT FROM movies)
                           OR EXISTS (SELECT FROM genres) THEN RETURN; END IF;
                        INSERT INTO cinemas(name, city, address, created_by)
                            VALUES ('TicketBooking Demo', 'Hanoi', 'Demo location', 'demo-seed')
                            RETURNING id INTO cinema_key;
                        INSERT INTO halls(name, cinema_id) VALUES ('Hall A', cinema_key)
                            RETURNING id INTO hall_key;
                        -- Raw SQL bypasses the Seat entity's sequence generator.
                        INSERT INTO seats(id, hall_id, seat_code, seat_type)
                            SELECT nextval('seat_id_gen'), hall_key, 'A' || n,
                                   CASE WHEN n <= 8 THEN 'STANDARD' ELSE 'VIP' END
                            FROM generate_series(1, 12) n;
                        INSERT INTO genres(name) VALUES ('Adventure') RETURNING id INTO genre_key;
                        INSERT INTO movies(title, duration_minutes, release_date, created_by)
                            VALUES ('The Last Tram to Hanoi', 100, CURRENT_DATE, 'demo-seed')
                            RETURNING id INTO movie_key;
                        INSERT INTO movie_genre(movie_id, genre_id) VALUES (movie_key, genre_key);
                    ELSE
                        SELECT id INTO hall_key FROM halls WHERE cinema_id = cinema_key AND name = 'Hall A';
                        SELECT id INTO movie_key FROM movies WHERE created_by = 'demo-seed'
                            AND title = 'The Last Tram to Hanoi';
                    END IF;
                    IF hall_key IS NULL OR movie_key IS NULL THEN RETURN; END IF;
                    INSERT INTO showtime(movie_id, hall_id, start_time, end_time, price)
                        SELECT movie_key, hall_key, slot, slot + interval '100 minutes', 80000
                        FROM (SELECT (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date + n + time '19:00' AS slot
                              FROM generate_series(1, 7) n) dates
                        ON CONFLICT DO NOTHING;
                END $demo$
                """);
    }
}
