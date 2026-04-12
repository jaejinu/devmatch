package com.devmatch.infra.oauth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

/**
 * OAuth2 로그인 실패 시 프론트 callback URL 로 {@code ?error=oauth_failed&reason=...} 파라미터와 함께 redirect.
 */
@Slf4j
@Component
public class OAuth2FailureHandler implements AuthenticationFailureHandler {

    @Value("${app.auth.frontend-redirect-url:http://localhost:3000/auth/callback}")
    private String frontendRedirectUrl;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String reason = exception.getMessage() == null ? "unknown" : exception.getMessage();
        log.warn("OAuth2 failure: {}", reason);
        String target = frontendRedirectUrl
            + (frontendRedirectUrl.contains("?") ? "&" : "?")
            + "error=oauth_failed"
            + "&reason=" + URLEncoder.encode(reason, StandardCharsets.UTF_8);
        response.sendRedirect(target);
    }
}
