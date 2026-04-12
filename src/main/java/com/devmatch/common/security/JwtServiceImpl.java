package com.devmatch.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * jjwt 0.12.6 기반 HMAC-SHA256 JWT 서비스.
 * Refresh 토큰의 jti 는 {@code refresh:{userId}:{jti}} 키로 Redis 에 저장되고, TTL 은 refreshTokenTtl.
 */
@Slf4j
@Service
public class JwtServiceImpl implements JwtService {

    private static final String CLAIM_NICK = "nick";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_JTI = "jti";

    private final JwtProperties properties;
    private final StringRedisTemplate redis;
    private final SecretKey key;

    public JwtServiceImpl(JwtProperties properties, StringRedisTemplate redis) {
        this.properties = properties;
        this.redis = redis;
        byte[] secretBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < 32) {
            throw new IllegalStateException(
                "app.jwt.secret must be at least 32 bytes for HMAC-SHA256");
        }
        this.key = Keys.hmacShaKeyFor(secretBytes);
    }

    @Override
    public String issueAccessToken(Long userId, String nickname) {
        Instant now = Instant.now();
        Instant exp = now.plus(properties.accessTokenTtl());
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim(CLAIM_NICK, nickname)
            .claim(CLAIM_ROLES, List.of("USER"))
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp))
            .signWith(key, Jwts.SIG.HS256)
            .compact();
    }

    @Override
    public String issueRefreshToken(Long userId) {
        String jti = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Instant exp = now.plus(properties.refreshTokenTtl());
        String token = Jwts.builder()
            .subject(String.valueOf(userId))
            .id(jti)
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp))
            .signWith(key, Jwts.SIG.HS256)
            .compact();
        redis.opsForValue().set(redisKey(userId, jti), "1", properties.refreshTokenTtl());
        return token;
    }

    @Override
    public Optional<AuthPrincipal> parseAccess(String token) {
        return parseClaims(token).map(claims -> {
            Long userId = Long.valueOf(claims.getSubject());
            String nick = claims.get(CLAIM_NICK, String.class);
            Object rawRoles = claims.get(CLAIM_ROLES);
            Set<String> roles = new HashSet<>();
            if (rawRoles instanceof List<?> list) {
                for (Object r : list) {
                    if (r != null) {
                        roles.add(r.toString());
                    }
                }
            }
            if (roles.isEmpty()) {
                roles.add("USER");
            }
            return new AuthPrincipal(userId, nick, roles);
        });
    }

    @Override
    public Optional<Long> parseRefresh(String token) {
        return parseClaims(token).map(claims -> Long.valueOf(claims.getSubject()));
    }

    @Override
    public void revokeRefresh(Long userId, String jti) {
        redis.delete(redisKey(userId, jti));
    }

    @Override
    public String rotateRefresh(String oldToken) {
        Optional<Claims> parsed = parseClaims(oldToken);
        if (parsed.isEmpty()) {
            return null;
        }
        Claims claims = parsed.get();
        Long userId = Long.valueOf(claims.getSubject());
        String jti = claims.getId();
        if (jti == null) {
            return null;
        }
        Boolean existed = redis.hasKey(redisKey(userId, jti));
        if (existed == null || !existed) {
            // Reuse detection: token is syntactically valid but not present in Redis.
            // Defensive: revoke all sessions to invalidate any stolen tokens.
            log.warn("Refresh token reuse detected for userId={}, jti={} — revoking all sessions",
                userId, jti);
            revokeAllRefresh(userId);
            return null;
        }
        // delete old and issue new
        redis.delete(redisKey(userId, jti));
        return issueRefreshToken(userId);
    }

    @Override
    public long revokeAllRefresh(Long userId) {
        String pattern = "refresh:" + userId + ":*";
        long deleted = 0L;
        ScanOptions options = ScanOptions.scanOptions().match(pattern).count(100).build();
        try (Cursor<byte[]> cursor = redis.getRequiredConnectionFactory()
            .getConnection()
            .keyCommands()
            .scan(options)) {
            while (cursor.hasNext()) {
                byte[] keyBytes = cursor.next();
                String k = new String(keyBytes, StandardCharsets.UTF_8);
                Boolean d = redis.delete(k);
                if (Boolean.TRUE.equals(d)) {
                    deleted++;
                }
            }
        } catch (Exception e) {
            log.warn("Failed to scan/delete refresh keys for userId={}: {}", userId, e.getMessage());
        }
        return deleted;
    }

    private Optional<Claims> parseClaims(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Jws<Claims> jws = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token);
            return Optional.of(jws.getPayload());
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private String redisKey(Long userId, String jti) {
        return "refresh:" + userId + ":" + jti;
    }
}
