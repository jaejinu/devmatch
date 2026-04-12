package com.devmatch.domain.user.dto;

import java.time.Instant;

public record TokenResponse(
    String accessToken,
    String refreshToken,
    Instant accessExpiresAt
) {
}
