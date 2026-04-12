package com.devmatch.domain.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devmatch.common.error.GlobalExceptionHandler;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.JwtAuthenticationToken;
import com.devmatch.domain.user.dto.UserProfileResponse;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class UserControllerTest {

    private MockMvc mockMvc;
    private UserService userService;
    private UserProfileEnricher enricher;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        enricher = mock(UserProfileEnricher.class);

        UserController controller = new UserController(userService, enricher);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        SecurityContextHolder.clearContext();
    }

    @Test
    void getMyProfile_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/me/profile"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void getMyProfile_authenticated_returns200() throws Exception {
        AuthPrincipal me = AuthPrincipal.of(42L, "alice");
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(me));
        try {
            UserProfileResponse profile = new UserProfileResponse(
                42L, "alice", "alice@example.com", null, "alice",
                "bio", null, ExperienceLevel.MID, Set.of(Role.BACKEND), List.of());
            when(userService.getProfile(42L)).thenReturn(profile);

            mockMvc.perform(get("/api/me/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(42))
                .andExpect(jsonPath("$.data.nickname").value("alice"))
                .andExpect(jsonPath("$.data.email").value("alice@example.com"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void updateMyProfile_returnsUpdatedProfile() throws Exception {
        AuthPrincipal me = AuthPrincipal.of(42L, "alice");
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(me));
        try {
            UserProfileResponse updated = new UserProfileResponse(
                42L, "ally", "alice@example.com", null, "alice",
                "new bio", "https://site", ExperienceLevel.SENIOR,
                Set.of(Role.BACKEND, Role.FULLSTACK), List.of());
            when(userService.updateProfile(eq(42L), any())).thenReturn(updated);

            String body = """
                {
                  "nickname": "ally",
                  "bio": "new bio",
                  "portfolio": "https://site",
                  "experienceLevel": "SENIOR",
                  "preferredRoles": ["BACKEND","FULLSTACK"]
                }
                """;
            mockMvc.perform(put("/api/me/profile")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("ally"))
                .andExpect(jsonPath("$.data.bio").value("new bio"))
                .andExpect(jsonPath("$.data.experienceLevel").value("SENIOR"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void getPublicProfile_omitsEmail() throws Exception {
        UserProfileResponse pub = new UserProfileResponse(
            99L, "bob", null, null, "bob",
            "hello", null, ExperienceLevel.JUNIOR, Set.of(Role.FRONTEND), List.of());
        when(userService.getPublicProfile(99L)).thenReturn(pub);

        mockMvc.perform(get("/api/users/99/profile"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.nickname").value("bob"))
            .andExpect(jsonPath("$.data.email").value((Object) null));
    }
}
