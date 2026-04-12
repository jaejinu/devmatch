package com.devmatch.domain.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.project.ProjectRole;
import com.devmatch.domain.project.ProjectRoleRepository;
import com.devmatch.domain.user.ExperienceLevel;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.TechStack;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import com.devmatch.domain.user.UserTechStack;
import com.devmatch.domain.user.UserTechStackRepository;
import com.devmatch.infra.github.GithubActivityService;
import com.devmatch.infra.github.model.ActivitySnapshot;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MatchingServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserTechStackRepository userTechStackRepository = mock(UserTechStackRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectRoleRepository projectRoleRepository = mock(ProjectRoleRepository.class);
    private final MatchScoreRepository matchScoreRepository = mock(MatchScoreRepository.class);
    private final MatchScoreQueryRepository matchScoreQueryRepository = mock(MatchScoreQueryRepository.class);
    private final GithubActivityService githubActivityService = mock(GithubActivityService.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final MatchingServiceImpl service = new MatchingServiceImpl(
        userRepository, userTechStackRepository, projectRepository, projectRoleRepository,
        matchScoreRepository, matchScoreQueryRepository, githubActivityService,
        new ObjectMapper(), null, null, entityManager
    );

    @Test
    void levelScore_sameLevelReturnsOne() {
        assertThat(MatchingServiceImpl.levelScore(ExperienceLevel.MID, ExperienceLevel.MID))
            .isEqualTo(1.0);
    }

    @Test
    void levelScore_oneStepDiffReturnsHalf() {
        assertThat(MatchingServiceImpl.levelScore(ExperienceLevel.JUNIOR, ExperienceLevel.MID))
            .isEqualTo(0.5);
    }

    @Test
    void levelScore_twoStepDiffReturnsFraction() {
        assertThat(MatchingServiceImpl.levelScore(ExperienceLevel.JUNIOR, ExperienceLevel.SENIOR))
            .isEqualTo(0.2);
    }

    @Test
    void levelScore_nullMeansUnknownReturnsHalf() {
        assertThat(MatchingServiceImpl.levelScore(null, ExperienceLevel.MID)).isEqualTo(0.5);
    }

    @Test
    void activityScore_logNormalisesCommits() {
        // 0 commits -> 0.0
        assertThat(MatchingServiceImpl.activityScoreFromSnapshot(
            new ActivitySnapshot(0, 0, 0, Map.of(), Instant.now()))).isEqualTo(0.0);
        // 9999 commits -> log10(10_000)/4 = 4/4 = 1.0
        assertThat(MatchingServiceImpl.activityScoreFromSnapshot(
            new ActivitySnapshot(9999, 0, 0, Map.of(), Instant.now()))).isEqualTo(1.0, within(1e-9));
        // null snapshot -> 0
        assertThat(MatchingServiceImpl.activityScoreFromSnapshot(null)).isEqualTo(0.0);
    }

    @Test
    void calculate_combinesAllWeights_andPersistsScore() {
        // Host SENIOR, user MID -> levelScore 0.5
        User host = userWithId(1L, ExperienceLevel.SENIOR, "host-gh");
        User me = userWithId(2L, ExperienceLevel.MID, "user-gh");
        me.updateProfile(null, null, null, ExperienceLevel.MID, Set.of(Role.BACKEND));

        Project p = Project.create(host, "p", null, ProjectCategory.WEB, 4, null, Set.of(1L, 2L));
        setId(p, 77L);

        when(userRepository.findById(2L)).thenReturn(Optional.of(me));
        when(projectRepository.findById(77L)).thenReturn(Optional.of(p));

        UserTechStack uts1 = mock(UserTechStack.class);
        TechStack ts1 = mock(TechStack.class);
        when(ts1.getId()).thenReturn(1L);
        when(uts1.getTechStack()).thenReturn(ts1);
        // user knows tech 1 only, project wants 1+2 -> jaccard 1/2 = 0.5
        when(userTechStackRepository.findAllByUserId(2L)).thenReturn(List.of(uts1));

        // project wants BACKEND role; user prefers BACKEND -> 1.0
        ProjectRole pr = mock(ProjectRole.class);
        when(pr.getRole()).thenReturn(Role.BACKEND);
        when(projectRoleRepository.findAllByProject_Id(77L)).thenReturn(List.of(pr));

        // 9999 commits -> activity 1.0
        when(githubActivityService.snapshot("user-gh"))
            .thenReturn(new ActivitySnapshot(9999, 1, 0, Map.of(), Instant.now()));

        when(matchScoreRepository.findByUserIdAndProjectId(2L, 77L)).thenReturn(Optional.empty());
        when(matchScoreRepository.save(any(MatchScore.class))).thenAnswer(inv -> inv.getArgument(0));

        double total = service.calculate(2L, 77L);

        // tech=0.5, level=0.5, role=1.0, activity=1.0
        // total = 0.5*0.4 + 0.5*0.2 + 1.0*0.2 + 1.0*0.2 = 0.2 + 0.1 + 0.2 + 0.2 = 0.7
        assertThat(total).isEqualTo(0.7, within(1e-9));
        verify(matchScoreRepository, times(1)).save(any(MatchScore.class));
    }

    @Test
    void calculate_updatesExistingRow_whenUpsert() {
        User host = userWithId(1L, ExperienceLevel.MID, "host");
        User me = userWithId(2L, ExperienceLevel.MID, null); // null github -> activity 0
        Project p = Project.create(host, "p", null, ProjectCategory.WEB, 4, null, Set.of());
        setId(p, 77L);

        when(userRepository.findById(2L)).thenReturn(Optional.of(me));
        when(projectRepository.findById(77L)).thenReturn(Optional.of(p));
        when(userTechStackRepository.findAllByUserId(2L)).thenReturn(List.of());
        when(projectRoleRepository.findAllByProject_Id(77L)).thenReturn(List.of());

        MatchScore existing = MatchScoreFactory.create(2L, 77L, 0.0, 0.0, 0.0, 0.0, 0.0,
            null, java.time.LocalDateTime.now());
        when(matchScoreRepository.findByUserIdAndProjectId(2L, 77L)).thenReturn(Optional.of(existing));

        double total = service.calculate(2L, 77L);

        // tech=0 (both empty), level=1 (same MID), role=0 (no project roles), activity=0
        // total = 0 + 0.2 + 0 + 0 = 0.2
        assertThat(total).isEqualTo(0.2, within(1e-9));
        assertThat(existing.getScore()).isEqualTo(0.2, within(1e-9));
        assertThat(existing.getLevelScore()).isEqualTo(1.0);
        // no save on update path; existing row is mutated.
        verify(matchScoreRepository, times(0)).save(any(MatchScore.class));
    }

    @Test
    void top_delegatesToQueryRepository_whenCacheDisabled() {
        MatchScore m = MatchScoreFactory.create(7L, 11L, 0.9, 0.9, 1.0, 1.0, 1.0,
            "{}", java.time.LocalDateTime.now());
        when(matchScoreQueryRepository.topByUser(7L, 20)).thenReturn(List.of(m));

        var rows = service.top(7L, 20);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).projectId()).isEqualTo(11L);
        assertThat(rows.get(0).score()).isEqualTo(0.9);
    }

    private static User userWithId(Long id, ExperienceLevel lvl, String githubUsername) {
        User u = User.createFromGithub("gh-" + id, githubUsername == null ? "u" + id : githubUsername,
            "u" + id + "@ex.com", null);
        u.updateProfile(null, null, null, lvl, null);
        setId(u, id);
        if (githubUsername == null) {
            try {
                Field f = User.class.getDeclaredField("githubUsername");
                f.setAccessible(true);
                f.set(u, null);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        return u;
    }

    private static void setId(Object entity, Long id) {
        try {
            Field f = entity.getClass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(entity, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
