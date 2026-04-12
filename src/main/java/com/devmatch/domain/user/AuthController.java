package com.devmatch.domain.user;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CookieAuthResolver;
import com.devmatch.common.security.CurrentUser;
import com.devmatch.common.security.JwtProperties;
import com.devmatch.common.web.ApiResponse;
import com.devmatch.domain.user.dto.AuthLogoutRequest;
import com.devmatch.domain.user.dto.AuthRefreshRequest;
import com.devmatch.domain.user.dto.TokenResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtProperties jwtProperties;
    private final CookieAuthResolver cookieResolver;

    @PostMapping("/refresh")
    public ApiResponse<TokenResponse> refresh(
        @RequestBody(required = false) AuthRefreshRequest body,
        HttpServletRequest request,
        HttpServletResponse response
    ) {
        String refreshToken = (body != null && body.refreshToken() != null && !body.refreshToken().isBlank())
            ? body.refreshToken()
            : cookieResolver.resolveRefresh(request).orElse(null);

        TokenResponse tokens = authService.refresh(refreshToken);

        response.addHeader(HttpHeaders.SET_COOKIE,
            cookieResolver.buildAccessCookie(tokens.accessToken(), jwtProperties.accessTokenTtl()));
        response.addHeader(HttpHeaders.SET_COOKIE,
            cookieResolver.buildRefreshCookie(tokens.refreshToken(), jwtProperties.refreshTokenTtl()));

        return ApiResponse.ok(tokens);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
        @CurrentUser AuthPrincipal principal,
        @RequestBody(required = false) AuthLogoutRequest body,
        HttpServletResponse response
    ) {
        if (principal == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        authService.logout(principal.userId());
        // body.refreshToken() 이 있으면 해당 jti 만 추가로 지울 수 있으나 revokeAllRefresh 로 이미 커버됨.
        response.addHeader(HttpHeaders.SET_COOKIE, cookieResolver.clearAccessCookie());
        response.addHeader(HttpHeaders.SET_COOKIE, cookieResolver.clearRefreshCookie());
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@CurrentUser AuthPrincipal principal) {
        if (principal == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        return ApiResponse.ok(Map.of(
            "userId", principal.userId(),
            "nickname", principal.nickname() == null ? "" : principal.nickname(),
            "roles", principal.roles()
        ));
    }
}
