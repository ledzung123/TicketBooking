package com.example.TicketBooking.security;

import com.example.TicketBooking.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenProvider {
    private static final String TOKEN_USE = "token_use";
    private static final String ACCESS = "access";
    private static final String REFRESH = "refresh";

    @Value("${jwt.secret}")
    private String secret;

    @Getter
    @Value("${jwt.access-expiration-ms}")
    private long accessExpirationMs;

    @Getter
    @Value("${jwt.refresh-expiration-ms}")
    private long refreshExpirationMs;

    @PostConstruct
    void validateSigningKey() {
        // Reject an unusable key before the first login.
        getSigningKey();
    }

    public SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(User user) {
        Date now = new Date();

        return Jwts.builder()
                .subject(user.getEmail())
                .claim(TOKEN_USE, ACCESS)
                .claim("role", user.getRole().name()) // put role
                .issuedAt(new Date()) // set published time
                .expiration(new Date(now.getTime() + accessExpirationMs))
                .signWith(getSigningKey(), Jwts.SIG.HS256) // sign for token using secret key and HS256
                .compact(); // pack every thing into string
    }

    public String generateRefreshToken(User user) {
        Date now = new Date();

        return Jwts.builder() // build new JWT
                .subject(user.getEmail()) // put user's email into subject field(authorize)
                .claim(TOKEN_USE, REFRESH)
                .id(UUID.randomUUID().toString()) // generate random uuid string to put into jti field(db)
                .issuedAt(new Date())
                .expiration(new Date(now.getTime() + refreshExpirationMs))
                .signWith(getSigningKey(), Jwts.SIG.HS256)
                .compact();
    }

    public String extractAccessEmail(String token) {
        return parseToken(token, ACCESS).getSubject();
    }

    public Claims parseRefreshToken(String token) {
        Claims claims = parseToken(token, REFRESH);
        if (claims.getId() == null || claims.getId().isBlank()) {
            throw new JwtException("Missing refresh token ID");
        }
        return claims;
    }

    private Claims parseToken(String token, String expectedUse) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .require(TOKEN_USE, expectedUse)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
