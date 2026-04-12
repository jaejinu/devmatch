package com.devmatch.infra.oauth;

import com.devmatch.common.security.CookieAuthResolver;
import com.devmatch.common.security.JwtProperties;
import com.devmatch.common.security.JwtService;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.net.URLEncoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

/**
 * OAuth2 로그인 성공 시 JWT access/refresh 를 쿠키에 담고
 * 프론트엔드 callback URL 로 redirect 한다.
 * (쿼리스트링 {@code login=success})
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final CookieAuthResolver cookieResolver;
    private final UserRepository userRepository;

    @Value("${app.auth.frontend-redirect-url:http://localhost:3000/auth/callback}")
    private String frontendRedirectUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        if (!(authentication.getPrincipal() instanceof OAuth2User oAuth2User)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "OAuth2 principal missing");
            return;
        }
        Object userIdAttr = oAuth2User.getAttribute(CustomOAuth2UserService.USER_ID_ATTR);
        if (userIdAttr == null) {
            log.error("OAuth2 success handler: userId attribute not set on principal");
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "userId missing");
            return;
        }
        Long userId = ((Number) userIdAttr).longValue();

        String nickname = userRepository.findById(userId)
            .map(User::getNickname)
            .orElse(oAuth2User.getAttribute("login"));

        String accessToken = jwtService.issueAccessToken(userId, nickname);
        String refreshToken = jwtService.issueRefreshToken(userId);

        response.addHeader(HttpHeaders.SET_COOKIE,
            cookieResolver.buildAccessCookie(accessToken, jwtProperties.accessTokenTtl()));
        response.addHeader(HttpHeaders.SET_COOKIE,
            cookieResolver.buildRefreshCookie(refreshToken, jwtProperties.refreshTokenTtl()));

        String target = frontendRedirectUrl
            + (frontendRedirectUrl.contains("?") ? "&" : "?")
            + "login=success"
            + "&uid=" + URLEncoder.encode(String.valueOf(userId), StandardCharsets.UTF_8);

        log.info("OAuth2 success: userId={}, redirecting to frontend", userId);
        response.sendRedirect(target);
    }
}
