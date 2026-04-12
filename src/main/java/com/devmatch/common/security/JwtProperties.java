package com.devmatch.common.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 관련 설정. `app.jwt.*` 프로퍼티에서 바인딩된다.
 * secret은 최소 32바이트여야 한다 (HMAC-SHA256).
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
    String secret,
    Duration accessTokenTtl,
    Duration refreshTokenTtl
) {
}
