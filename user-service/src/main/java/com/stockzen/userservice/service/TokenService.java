
package com.stockzen.userservice.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Service
public class TokenService {

    @Value("${jwt.secret}")
    private String secret;

    private final long ACCESS_TOKEN_EXPIRY = 15 * 60 * 1000;
    private final long REFRESH_TOKEN_EXPIRY =
            7L * 24 * 60 * 60 * 1000;

    private SecretKey getSigningKey() {

        return Keys.hmacShaKeyFor(
                secret.getBytes(StandardCharsets.UTF_8)
        );
    }

    // Generate Access Token
    public String generateAccessToken(
            String userId, String email) {

        Date now = new Date();

        return Jwts.builder()
                .subject(userId)
                .claim("email", email)
                .claim("type", "ACCESS")
                .issuedAt(now)
                .expiration(
                        new Date(now.getTime() + ACCESS_TOKEN_EXPIRY)
                )
                .signWith(getSigningKey())
                .compact();
    }

    // Generate Refresh Token
    public String generateRefreshToken(String userId) {

        Date now = new Date();

        return Jwts.builder()
                .subject(userId)
                .claim("type", "REFRESH")
                .issuedAt(now)
                .expiration(
                        new Date(now.getTime() + REFRESH_TOKEN_EXPIRY)
                )
                .signWith(getSigningKey())
                .compact();
    }
}
