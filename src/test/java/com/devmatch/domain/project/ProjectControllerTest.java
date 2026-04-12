package com.devmatch.domain.project;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devmatch.common.error.GlobalExceptionHandler;
import com.devmatch.common.security.AuthPrincipal;
import com.devmatch.common.security.JwtAuthenticationToken;
import com.devmatch.domain.project.dto.ProjectDetailResponse;
import com.devmatch.domain.user.dto.UserSummaryResponse;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ProjectControllerTest {

    private MockMvc mockMvc;
    private ProjectService projectService;

    @BeforeEach
    void setUp() {
        projectService = mock(ProjectService.class);
        ProjectController controller = new ProjectController(projectService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_unauthenticated_returns401() throws Exception {
        mockMvc.perform(post("/api/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"hi","category":"WEB"}
                    """))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void create_happyPath_returns201() throws Exception {
        AuthPrincipal me = AuthPrincipal.of(10L, "host");
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(me));
        try {
            UserSummaryResponse hostSummary = new UserSummaryResponse(10L, "host", null, null);
            ProjectDetailResponse resp = new ProjectDetailResponse(
                99L, hostSummary, "hi", null, ProjectStatus.RECRUITING, ProjectCategory.WEB,
                8, null, Set.of(), List.of()
            );
            when(projectService.create(eq(10L), any())).thenReturn(resp);

            mockMvc.perform(post("/api/projects")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"title":"hi","category":"WEB","durationWeeks":8}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value(99))
                .andExpect(jsonPath("$.data.status").value("RECRUITING"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void get_returnsDetail() throws Exception {
        UserSummaryResponse hostSummary = new UserSummaryResponse(10L, "host", null, null);
        ProjectDetailResponse resp = new ProjectDetailResponse(
            99L, hostSummary, "hi", null, ProjectStatus.RECRUITING, ProjectCategory.WEB,
            8, null, Set.of(), List.of()
        );
        when(projectService.findDetail(99L)).thenReturn(resp);

        mockMvc.perform(get("/api/projects/99"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(99));
    }
}
