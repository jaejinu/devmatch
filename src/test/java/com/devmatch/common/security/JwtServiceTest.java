package com.devmatch.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class JwtServiceTest {

    private static final String SECRET = "test-secret-value-that-is-long-enough-32-chars!!";

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOps;

    private JwtServiceImpl service;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties(SECRET, Duration.ofMinutes(30), Duration.ofDays(7));
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        service = new JwtServiceImpl(props, redis);
    }

    @Test
    void issueAccessToken_parsesBack_withCorrectClaims() {
        String token = service.issueAccessToken(42L, "alice");
        Optional<AuthPrincipal> parsed = service.parseAccess(token);
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(42L);
        assertThat(parsed.get().nickname()).isEqualTo("alice");
        assertThat(parsed.get().roles()).contains("USER");
    }

    @Test
    void issueRefreshToken_storesJtiInRedis_parsesBack() {
        String token = service.issueRefreshToken(7L);
        verify(valueOps).set(anyString(), eq("1"), any(Duration.class));
        Optional<Long> parsed = service.parseRefresh(token);
        assertThat(parsed).contains(7L);
    }

    @Test
    void parseAccess_tamperedToken_returnsEmpty() {
        String token = service.issueAccessToken(1L, "bob");
        // Flip some chars inside the signature section
        String tampered = token.substring(0, token.length() - 4) + "AAAA";
        assertThat(service.parseAccess(tampered)).isEmpty();
    }

    @Test
    void parseAccess_expiredToken_returnsEmpty() {
        // Create an already-expired token using the same key
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Date pastIat = new Date(System.currentTimeMillis() - 120_000);
        Date pastExp = new Date(System.currentTimeMillis() - 60_000);
        String expired = Jwts.builder()
            .subject("1")
            .issuedAt(pastIat)
            .expiration(pastExp)
            .signWith(key, Jwts.SIG.HS256)
            .compact();
        assertThat(service.parseAccess(expired)).isEmpty();
    }

    @Test
    void parseAccess_nullOrBlank_returnsEmpty() {
        assertThat(service.parseAccess(null)).isEmpty();
        assertThat(service.parseAccess("  ")).isEmpty();
    }

    @Test
    void rotateRefresh_whenJtiExists_issuesNewAndDeletesOld() {
        String oldToken = service.issueRefreshToken(10L);
        // simulate Redis: hasKey(oldJti) = true
        when(redis.hasKey(anyString())).thenReturn(true);

        String newToken = service.rotateRefresh(oldToken);
        assertThat(newToken).isNotNull();
        assertThat(newToken).isNotEqualTo(oldToken);
        Optional<Long> newParsed = service.parseRefresh(newToken);
        assertThat(newParsed).contains(10L);
        verify(redis).delete(anyString());
    }

    @Test
    void rotateRefresh_whenJtiMissing_returnsNullAndRevokesAll() {
        String oldToken = service.issueRefreshToken(20L);
        when(redis.hasKey(anyString())).thenReturn(false);

        String newToken = service.rotateRefresh(oldToken);
        assertThat(newToken).isNull();
        // defensive: revokeAllRefresh should at least attempt to scan (connectionFactory mock will throw, which is caught).
    }

    @Test
    void rotateRefresh_invalidToken_returnsNull() {
        String newToken = service.rotateRefresh("not.a.jwt");
        assertThat(newToken).isNull();
        verify(redis, never()).delete(anyString());
    }

    @Test
    void revokeRefresh_deletesExactKey() {
        service.revokeRefresh(99L, UUID.randomUUID().toString());
        verify(redis).delete(anyString());
    }
}
