package com.devmatch.domain.user;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.error.GlobalExceptionHandler;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.CookieAuthResolver;
import com.devmatch.common.security.JwtAuthenticationToken;
import com.devmatch.common.security.JwtProperties;
import com.devmatch.domain.user.dto.TokenResponse;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Standalone-MockMvc slice test. Avoids loading a full Spring context so that
 * {@code @EnableJpaAuditing} on {@link com.devmatch.DevMatchApplication} does not
 * try to instantiate a JPA metamodel with no entities.
 */
class AuthControllerTest {

    private MockMvc mockMvc;
    private AuthService authService;
    private JwtProperties jwtProperties;
    private CookieAuthResolver cookieResolver;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        jwtProperties = mock(JwtProperties.class);
        lenient().when(jwtProperties.accessTokenTtl()).thenReturn(Duration.ofHours(1));
        lenient().when(jwtProperties.refreshTokenTtl()).thenReturn(Duration.ofDays(7));
        cookieResolver = new CookieAuthResolver(false, "Lax", "");

        AuthController controller = new AuthController(authService, jwtProperties, cookieResolver);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        SecurityContextHolder.clearContext();
    }

    @Test
    void refresh_happyPath_returns200() throws Exception {
        TokenResponse fake = new TokenResponse("new-access", "new-refresh", Instant.now().plusSeconds(3600));
        when(authService.refresh(anyString())).thenReturn(fake);

        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"old-refresh\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.accessToken").value("new-access"))
            .andExpect(jsonPath("$.data.refreshToken").value("new-refresh"));
    }

    @Test
    void refresh_invalidToken_returns401() throws Exception {
        when(authService.refresh(anyString()))
            .thenThrow(new ApiException(ErrorCode.UNAUTHORIZED));

        mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"bad\"}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void me_unauthenticated_returns401() throws Exception {
        // standalone MockMvc has no Spring Security; controller-level null check throws ApiException
        SecurityContextHolder.clearContext();
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void me_authenticated_returns200WithPrincipal() throws Exception {
        AuthPrincipal principal = AuthPrincipal.of(123L, "alice");
        SecurityContextHolder.getContext()
            .setAuthentication(new JwtAuthenticationToken(principal));
        try {
            mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(123))
                .andExpect(jsonPath("$.data.nickname").value("alice"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
