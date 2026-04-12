package com.devmatch.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Access 토큰을 Authorization 헤더 또는 {@code dm_access} 쿠키에서 꺼내
 * {@link JwtAuthenticationToken} 으로 변환, SecurityContext 에 설정한다.
 *
 * 토큰이 없거나 파싱에 실패하면 컨텍스트를 비운 상태로 필터 체인을 계속 진행한다.
 * 인증이 필요한 경로는 SecurityConfig 가 401 을 반환한다.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final CookieAuthResolver cookieResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
        throws ServletException, IOException {
        resolveToken(request)
            .flatMap(jwtService::parseAccess)
            .ifPresent(principal -> {
                JwtAuthenticationToken auth = new JwtAuthenticationToken(principal);
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        filterChain.doFilter(request, response);
    }

    private Optional<String> resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                return Optional.of(token);
            }
        }
        return cookieResolver.resolveAccess(request);
    }
}
