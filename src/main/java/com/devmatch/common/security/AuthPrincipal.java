package com.devmatch.common.security;

import java.util.Set;

/**
 * 인증된 사용자의 요약 정보. Spring Security Authentication 의 principal 로 사용된다.
 */
public record AuthPrincipal(Long userId, String nickname, Set<String> roles) {

    public static AuthPrincipal of(Long userId, String nickname) {
        return new AuthPrincipal(userId, nickname, Set.of("USER"));
    }
}
