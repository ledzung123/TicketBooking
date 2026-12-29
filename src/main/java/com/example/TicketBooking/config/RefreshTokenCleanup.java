package com.example.TicketBooking.config;

import com.example.TicketBooking.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@RequiredArgsConstructor
public class RefreshTokenCleanup {
    private final RefreshTokenRepository tokens;

    // Expired JWTs may never reach the database lookup during refresh.
    @Scheduled(cron = "0 0 * * * *", zone = "UTC")
    @Transactional
    public void removeExpiredSessions() {
        tokens.deleteExpired(Instant.now());
    }
}
