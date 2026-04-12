package com.devmatch.common.security;

import java.util.Optional;

/**
 * JWT 발급 / 파싱 / refresh 회전 / revoke 인터페이스.
 * 파싱 실패 시 예외를 던지지 않고 {@link Optional#empty()} 를 돌려준다 — 호출측에서 401 로 처리.
 */
public interface JwtService {

    String issueAccessToken(Long userId, String nickname);

    String issueRefreshToken(Long userId);

    Optional<AuthPrincipal> parseAccess(String token);

    /** @return refresh 토큰에서 추출한 userId */
    Optional<Long> parseRefresh(String token);

    void revokeRefresh(Long userId, String jti);

    /**
     * 기존 refresh 를 parse → Redis 에서 jti 삭제 → 새 refresh 발급 → Redis 저장.
     * 기존 토큰이 Redis 에 존재하지 않으면 {@code null} 반환 (호출측 401).
     */
    String rotateRefresh(String oldToken);

    /** 해당 userId 에 묶인 모든 refresh 토큰 세션을 삭제한다. */
    long revokeAllRefresh(Long userId);
}
