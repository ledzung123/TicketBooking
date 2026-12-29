package com.example.TicketBooking.repository;

import com.example.TicketBooking.entity.RefreshToken;
import java.time.Instant;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {
    Optional<RefreshToken> findByToken(String token);
    void deleteByUserId(Long userId);
    boolean existsByUserId(Long userId);

    @Modifying
    @Query("delete from RefreshToken t where t.expiryDate <= :now")
    int deleteExpired(@Param("now") Instant now);
}
