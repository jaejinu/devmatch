package com.devmatch.domain.matching;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devmatch.common.error.GlobalExceptionHandler;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.JwtAuthenticationToken;
import com.devmatch.domain.matching.dto.MatchRecommendationResponse;
import com.devmatch.domain.matching.dto.MatchScoreSnapshotDto;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class MatchingControllerTest {

    private MockMvc mockMvc;
    private MatchingService matchingService;

    @BeforeEach
    void setUp() {
        matchingService = mock(MatchingService.class);
        MatchingController controller = new MatchingController(matchingService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        SecurityContextHolder.clearContext();
    }

    @Test
    void recommendations_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/me/recommendations"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void recommendations_happyPath_returnsRows() throws Exception {
        AuthPrincipal me = AuthPrincipal.of(7L, "me");
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(me));
        try {
            MatchRecommendationResponse row = new MatchRecommendationResponse(
                11L, 0.85,
                new MatchScoreSnapshotDto(0.8, 1.0, 1.0, 0.5),
                "{\"tech\":0.8}",
                LocalDateTime.now()
            );
            when(matchingService.top(7L, 20)).thenReturn(List.of(row));

            mockMvc.perform(get("/api/me/recommendations").param("limit", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].projectId").value(11))
                .andExpect(jsonPath("$.data[0].score").value(0.85));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void recompute_invokesRecomputeForUser() throws Exception {
        AuthPrincipal me = AuthPrincipal.of(7L, "me");
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(me));
        try {
            doNothing().when(matchingService).recomputeForUser(7L);
            when(matchingService.top(7L, 20)).thenReturn(List.of());

            mockMvc.perform(post("/api/me/recommendations/recompute"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
            verify(matchingService, times(1)).recomputeForUser(7L);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
