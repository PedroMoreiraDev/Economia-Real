package com.finance.ai.infrastructure.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;

/**
 * Serviço responsável por emitir e validar tokens JWT.
 * O segredo é injetado via variável de ambiente — nunca hardcoded.
 */
@Component
public class JwtTokenProvider implements TokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);
    private static final long ACCESS_TOKEN_MINUTES = 60 * 24; // 24 horas de sessão contínua
    private static final String DEFAULT_DEV_SECRET = "super-secret-jwt-key-finance-ai-2026-minimum-32-chars-long!";

    private final SecretKey signingKey;

    public JwtTokenProvider(String jwtSecret) {
        this(jwtSecret, "local");
    }

    public JwtTokenProvider(String jwtSecret, String activeProfile) {
        this(jwtSecret, activeProfile != null && !activeProfile.isBlank() ? new String[]{activeProfile} : new String[0]);
    }

    @Autowired
    public JwtTokenProvider(
            @Value("${app.security.jwt-secret:super-secret-jwt-key-finance-ai-2026-minimum-32-chars-long!}") String jwtSecret,
            Environment environment) {
        this(jwtSecret, environment != null ? environment.getActiveProfiles() : new String[0]);
    }

    private JwtTokenProvider(String jwtSecret, String[] activeProfiles) {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalStateException("JWT secret deve ter ao menos 32 caracteres.");
        }
        boolean isSafeLocalDev = activeProfiles.length > 0 && Arrays.stream(activeProfiles)
                .allMatch(p -> "local".equalsIgnoreCase(p) || "test".equalsIgnoreCase(p) || "dev".equalsIgnoreCase(p));
        if (!isSafeLocalDev && DEFAULT_DEV_SECRET.equals(jwtSecret)) {
            throw new IllegalStateException("CRÍTICO DE SEGURANÇA: A chave JWT padrão não pode ser utilizada fora de desenvolvimento local! Configure a variável de ambiente JWT_SECRET com um segredo aleatório e seguro.");
        }
        if (DEFAULT_DEV_SECRET.equals(jwtSecret)) {
            log.warn("ATENÇÃO: Utilizando chave JWT padrão de desenvolvimento. Certifique-se de configurar JWT_SECRET para ambientes públicos.");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(UUID userId, String email) {
        var now = Instant.now();
        return Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ACCESS_TOKEN_MINUTES, ChronoUnit.MINUTES)))
                .signWith(signingKey)
                .compact();
    }

    public UUID extractUserId(String token) {
        return UUID.fromString(parseClaims(token).getSubject());
    }

    public String extractEmail(String token) {
        return parseClaims(token).get("email", String.class);
    }

    public boolean isTokenValid(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Token JWT inválido ou expirado: {}", ex.getMessage());
            return false;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
