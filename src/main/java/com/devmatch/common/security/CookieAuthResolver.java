package com.devmatch.common.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 인증 쿠키 (access / refresh) 추출·생성·삭제 헬퍼.
 * {@code SameSite=Lax}, {@code HttpOnly}, Path=/ 고정.
 * Secure 여부는 {@code app.auth.cookie.secure} 프로퍼티로 결정된다.
 */
@Component
public class CookieAuthResolver {

    public static final String ACCESS_COOKIE = "dm_access";
    public static final String REFRESH_COOKIE = "dm_refresh";

    private final boolean secure;
    private final String sameSite;
    private final String domain;

    public CookieAuthResolver(
        @Value("${app.auth.cookie.secure:false}") boolean secure,
        @Value("${app.auth.cookie.same-site:Lax}") String sameSite,
        @Value("${app.auth.cookie.domain:}") String domain
    ) {
        this.secure = secure;
        this.sameSite = sameSite;
        this.domain = (domain == null || domain.isBlank()) ? null : domain;
    }

    public Optional<String> resolveAccess(HttpServletRequest request) {
        return readCookie(request, ACCESS_COOKIE);
    }

    public Optional<String> resolveRefresh(HttpServletRequest request) {
        return readCookie(request, REFRESH_COOKIE);
    }

    public String buildAccessCookie(String token, Duration ttl) {
        return buildCookie(ACCESS_COOKIE, token, ttl);
    }

    public String buildRefreshCookie(String token, Duration ttl) {
        return buildCookie(REFRESH_COOKIE, token, ttl);
    }

    public String clearAccessCookie() {
        return buildCookie(ACCESS_COOKIE, "", Duration.ZERO);
    }

    public String clearRefreshCookie() {
        return buildCookie(REFRESH_COOKIE, "", Duration.ZERO);
    }

    public static String headerName() {
        return HttpHeaders.SET_COOKIE;
    }

    private Optional<String> readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
            .filter(c -> name.equals(c.getName()))
            .map(Cookie::getValue)
            .filter(v -> v != null && !v.isEmpty())
            .findFirst();
    }

    private String buildCookie(String name, String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
            .httpOnly(true)
            .secure(secure)
            .sameSite(sameSite)
            .path("/")
            .maxAge(maxAge);
        if (domain != null) {
            builder.domain(domain);
        }
        return builder.build().toString();
    }
}
