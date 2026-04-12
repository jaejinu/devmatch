package com.devmatch.domain.matching;

import com.devmatch.common.error.ApiException;
import com.devmatch.common.error.ErrorCode;
import com.devmatch.common.metric.MetricNames;
import com.devmatch.domain.matching.dto.MatchRecommendationResponse;
import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.project.ProjectRole;
import com.devmatch.domain.project.ProjectRoleRepository;
import com.devmatch.domain.project.ProjectStatus;
import com.devmatch.domain.user.ExperienceLevel;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import com.devmatch.domain.user.UserTechStack;
import com.devmatch.domain.user.UserTechStackRepository;
import com.devmatch.infra.github.GithubActivityService;
import com.devmatch.infra.github.model.ActivitySnapshot;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Concrete {@link MatchingService}. All score math lives here; the Jaccard core is
 * delegated to {@link JaccardMatcher} so it can be unit-tested independently.
 *
 * <p>Caching strategy: top-N per user in Redis for 24h. Writes (calculate /
 * recompute) invalidate the affected user's key. The batch job touches many users,
 * so per-row invalidation inside {@link #calculate(Long, Long)} does the right thing
 * without a dedicated flush step.
 */
@Slf4j
@Service
public class MatchingServiceImpl implements MatchingService {

    static final double TECH_WEIGHT = 0.40;
    static final double LEVEL_WEIGHT = 0.20;
    static final double ROLE_WEIGHT = 0.20;
    static final double ACTIVITY_WEIGHT = 0.20;

    static final Duration CACHE_TTL = Duration.ofHours(24);
    static final String CACHE_PREFIX = "match:user:";

    private final UserRepository userRepository;
    private final UserTechStackRepository userTechStackRepository;
    private final ProjectRepository projectRepository;
    private final ProjectRoleRepository projectRoleRepository;
    private final MatchScoreRepository matchScoreRepository;
    private final MatchScoreQueryRepository matchScoreQueryRepository;
    private final GithubActivityService githubActivityService;
    private final ObjectMapper objectMapper;
    @Nullable private final StringRedisTemplate redis;
    @Nullable private final MeterRegistry meterRegistry;
    private final EntityManager entityManager;

    public MatchingServiceImpl(UserRepository userRepository,
                               UserTechStackRepository userTechStackRepository,
                               ProjectRepository projectRepository,
                               ProjectRoleRepository projectRoleRepository,
                               MatchScoreRepository matchScoreRepository,
                               MatchScoreQueryRepository matchScoreQueryRepository,
                               GithubActivityService githubActivityService,
                               ObjectMapper objectMapper,
                               @Nullable StringRedisTemplate redis,
                               @Nullable MeterRegistry meterRegistry,
                               EntityManager entityManager) {
        this.userRepository = userRepository;
        this.userTechStackRepository = userTechStackRepository;
        this.projectRepository = projectRepository;
        this.projectRoleRepository = projectRoleRepository;
        this.matchScoreRepository = matchScoreRepository;
        this.matchScoreQueryRepository = matchScoreQueryRepository;
        this.githubActivityService = githubActivityService;
        this.objectMapper = objectMapper;
        this.redis = redis;
        this.meterRegistry = meterRegistry;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MatchRecommendationResponse> top(Long userId, int limit) {
        if (userId == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
        int capped = Math.min(Math.max(limit, 1), 100);
        String key = CACHE_PREFIX + userId;

        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    List<MatchRecommendationResponse> parsed = objectMapper.readValue(
                        cached, new TypeReference<List<MatchRecommendationResponse>>() {});
                    if (parsed.size() >= capped) {
                        return parsed.subList(0, capped);
                    }
                }
            } catch (Exception e) {
                log.warn("match cache read failed for userId={}: {}", userId, e.getMessage());
            }
        }

        List<MatchRecommendationResponse> rows = matchScoreQueryRepository.topByUser(userId, capped)
            .stream()
            .map(MatchRecommendationResponse::of)
            .toList();

        if (redis != null && !rows.isEmpty()) {
            try {
                redis.opsForValue().set(key, objectMapper.writeValueAsString(rows), CACHE_TTL);
            } catch (Exception e) {
                log.warn("match cache write failed for userId={}: {}", userId, e.getMessage());
            }
        }
        return rows;
    }

    @Override
    @Transactional
    public double calculate(Long userId, Long projectId) {
        Timer.Sample sample = meterRegistry != null ? Timer.start(meterRegistry) : null;
        try {
            User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "user not found: " + userId));
            Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "project not found: " + projectId));

            return calculateInternal(user, project);
        } finally {
            if (sample != null && meterRegistry != null) {
                sample.stop(meterRegistry.timer(MetricNames.MATCHING_DURATION));
            }
        }
    }

    @Override
    @Transactional
    public void recomputeForUser(Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "user not found: " + userId));
        List<Project> projects = projectRepository.findAllByStatus(ProjectStatus.RECRUITING);
        for (Project project : projects) {
            try {
                calculateInternal(user, project);
            } catch (Exception e) {
                log.warn("recomputeForUser: scoring failed userId={} projectId={}: {}",
                    userId, project.getId(), e.getMessage());
            }
        }
        invalidateUserCache(userId);
    }

    @Override
    @Transactional
    public void recomputeForProject(Long projectId) {
        Project project = projectRepository.findById(projectId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "project not found: " + projectId));

        Set<Long> candidateUserIds = resolveCandidates(project);
        if (candidateUserIds.isEmpty()) {
            log.debug("recomputeForProject: no candidates for projectId={}", projectId);
            return;
        }

        List<User> users = userRepository.findAllById(candidateUserIds);
        for (User user : users) {
            try {
                calculateInternal(user, project);
            } catch (Exception e) {
                log.warn("recomputeForProject: scoring failed userId={} projectId={}: {}",
                    user.getId(), projectId, e.getMessage());
            }
        }
    }

    /** Pre-filter candidates via project tech stacks (native query on join table). */
    @SuppressWarnings("unchecked")
    private Set<Long> resolveCandidates(Project project) {
        Set<Long> techStackIds = project.getTechStackIds();
        if (techStackIds == null || techStackIds.isEmpty()) {
            // No tech filter → every user is a candidate.
            // TODO: restrict to users active within last 30 days once last_login_at exists.
            return userRepository.findAll().stream()
                .map(User::getId)
                .collect(Collectors.toSet());
        }
        List<Number> ids = entityManager.createNativeQuery(
                "SELECT DISTINCT user_id FROM user_tech_stacks WHERE tech_stack_id IN (:ids)")
            .setParameter("ids", techStackIds)
            .getResultList();
        return ids.stream().map(Number::longValue).collect(Collectors.toSet());
    }

    private double calculateInternal(User user, Project project) {
        Set<Long> userTechIds = userTechStackRepository.findAllByUserId(user.getId()).stream()
            .map(UserTechStack::getTechStack)
            .filter(ts -> ts != null && ts.getId() != null)
            .map(ts -> ts.getId())
            .collect(Collectors.toCollection(HashSet::new));

        double tech = JaccardMatcher.jaccard(userTechIds, project.getTechStackIds());
        double level = levelScore(user.getExperienceLevel(),
            project.getHost() == null ? null : project.getHost().getExperienceLevel());
        double role = roleScore(user.getPreferredRoles(), project.getId());
        double activity = activityScore(user.getGithubUsername());

        double total = tech * TECH_WEIGHT
            + level * LEVEL_WEIGHT
            + role * ROLE_WEIGHT
            + activity * ACTIVITY_WEIGHT;

        String reasons = buildReasons(tech, level, role, activity);
        LocalDateTime now = LocalDateTime.now();

        Optional<MatchScore> existing = matchScoreRepository
            .findByUserIdAndProjectId(user.getId(), project.getId());
        if (existing.isPresent()) {
            existing.get().updateScores(total, tech, level, role, activity, reasons, now);
        } else {
            matchScoreRepository.save(
                MatchScoreFactory.create(user.getId(), project.getId(),
                    total, tech, level, role, activity, reasons, now));
        }

        invalidateUserCache(user.getId());
        return total;
    }

    static double levelScore(@Nullable ExperienceLevel userLevel,
                             @Nullable ExperienceLevel hostLevel) {
        if (userLevel == null || hostLevel == null) {
            return 0.5;
        }
        int diff = Math.abs(userLevel.ordinal() - hostLevel.ordinal());
        return switch (diff) {
            case 0 -> 1.0;
            case 1 -> 0.5;
            case 2 -> 0.2;
            default -> 0.0;
        };
    }

    private double roleScore(Set<Role> preferred, Long projectId) {
        List<ProjectRole> roles = projectRoleRepository.findAllByProject_Id(projectId);
        if (roles.isEmpty() || preferred == null || preferred.isEmpty()) {
            return 0.0;
        }
        Set<Role> projectRoleSet = roles.stream().map(ProjectRole::getRole)
            .collect(Collectors.toCollection(HashSet::new));
        long inter = preferred.stream().filter(projectRoleSet::contains).count();
        return projectRoleSet.isEmpty() ? 0.0 : (double) inter / (double) projectRoleSet.size();
    }

    /**
     * Log-normalised commit count for the user's GitHub activity. 10k commits over
     * six months saturates at 1.0 ({@code log10(10_001)/4.0 ≈ 1.0}); zero activity
     * or missing GitHub username returns 0.0.
     */
    private double activityScore(@Nullable String githubUsername) {
        if (githubUsername == null || githubUsername.isBlank()) {
            return 0.0;
        }
        ActivitySnapshot snap;
        try {
            snap = githubActivityService.snapshot(githubUsername);
        } catch (Exception e) {
            log.debug("activity lookup failed for {}: {}", githubUsername, e.getMessage());
            return 0.0;
        }
        return activityScoreFromSnapshot(snap);
    }

    static double activityScoreFromSnapshot(@Nullable ActivitySnapshot snap) {
        if (snap == null) {
            return 0.0;
        }
        int commits = Math.max(0, snap.commitsLast6Months());
        double raw = Math.log10(commits + 1.0) / 4.0;
        return Math.max(0.0, Math.min(1.0, raw));
    }

    private String buildReasons(double tech, double level, double role, double activity) {
        try {
            return objectMapper.writeValueAsString(java.util.Map.of(
                "tech", round2(tech),
                "level", round2(level),
                "role", round2(role),
                "activity", round2(activity)
            ));
        } catch (Exception e) {
            return null;
        }
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private void invalidateUserCache(Long userId) {
        if (redis == null) return;
        try {
            redis.delete(CACHE_PREFIX + userId);
        } catch (Exception e) {
            log.warn("match cache invalidate failed for userId={}: {}", userId, e.getMessage());
        }
    }
}
