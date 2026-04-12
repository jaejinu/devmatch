package com.devmatch.domain.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.devmatch.domain.matching.dto.MatchRecommendationResponse;
import com.devmatch.domain.project.Project;
import com.devmatch.domain.project.ProjectCategory;
import com.devmatch.domain.project.ProjectFactory;
import com.devmatch.domain.project.ProjectRepository;
import com.devmatch.domain.project.ProjectRoleFactory;
import com.devmatch.domain.project.ProjectRoleRepository;
import com.devmatch.domain.techstack.TechStackRepository;
import com.devmatch.domain.user.Role;
import com.devmatch.domain.user.TechCategory;
import com.devmatch.domain.user.TechStack;
import com.devmatch.domain.user.User;
import com.devmatch.domain.user.UserRepository;
import com.devmatch.domain.user.UserTechStack;
import com.devmatch.domain.user.UserTechStackRepository;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import com.devmatch.infra.github.GithubActivityService;
import com.devmatch.infra.github.model.ActivitySnapshot;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * End-to-end: seed 1 host + 1 candidate + 1 RECRUITING project -> run the
 * Spring Batch matchingJob -> assert a MatchScore row exists for the candidate
 * and the top-N endpoint sees it (proving cache invalidation / warm-read flow).
 */
@Testcontainers
@SpringBootTest(
    classes = {com.devmatch.DevMatchApplication.class},
    properties = {
        "spring.profiles.active=test",
        "spring.batch.job.enabled=false",
        "spring.autoconfigure.exclude=" +
            "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchClientAutoConfiguration," +
            "org.springframework.boot.autoconfigure.elasticsearch.ElasticsearchRestClientAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchDataAutoConfiguration," +
            "org.springframework.boot.autoconfigure.data.elasticsearch.ElasticsearchRepositoriesAutoConfiguration"
    }
)
class MatchingJobIntegrationTest {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
        .withDatabaseName("devmatch").withUsername("devmatch").withPassword("devmatch");

    @Container
    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
        .withExposedPorts(6379);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("app.jwt.secret", () -> "test-secret-value-that-is-long-enough-32-chars!!");
        registry.add("spring.security.oauth2.client.registration.github.client-id", () -> "test-client-id");
        registry.add("spring.security.oauth2.client.registration.github.client-secret", () -> "test-client-secret");
    }

    @Autowired UserRepository userRepository;
    @Autowired UserTechStackRepository userTechStackRepository;
    @Autowired ProjectRepository projectRepository;
    @Autowired ProjectRoleRepository projectRoleRepository;
    @Autowired TechStackRepository techStackRepository;
    @Autowired MatchScoreRepository matchScoreRepository;
    @Autowired MatchingService matchingService;
    @Autowired JobLauncher jobLauncher;
    @Autowired Job matchingJob;
    @Autowired StringRedisTemplate redis;

    @MockBean GithubActivityService githubActivityService;

    @Test
    void batchRun_populatesMatchScores_andInvalidatesCache() throws Exception {
        Mockito.when(githubActivityService.snapshot(Mockito.anyString()))
            .thenReturn(new ActivitySnapshot(100, 2, 1, Map.of(), Instant.now()));

        String ts = String.valueOf(System.nanoTime());
        User host = userRepository.save(User.createFromGithub("h-" + ts, "host-" + ts,
            "h-" + ts + "@ex.com", null));
        User applicant = userRepository.save(User.createFromGithub("a-" + ts, "applicant-" + ts,
            "a-" + ts + "@ex.com", null));
        applicant.updateProfile(null, null, null,
            com.devmatch.domain.user.ExperienceLevel.MID, Set.of(Role.BACKEND));
        userRepository.save(applicant);

        TechStack java = techStackRepository.save(newTechStack("Java-" + ts, TechCategory.LANGUAGE));
        userTechStackRepository.save(newUserTechStack(applicant, java,
            com.devmatch.domain.user.Proficiency.EXPERT));

        Project project = projectRepository.save(ProjectFactory.create(
            host, "Batch seed " + ts, "desc", ProjectCategory.WEB, 8, null, Set.of(java.getId())));
        projectRoleRepository.save(ProjectRoleFactory.create(project, Role.BACKEND, 2, "BE"));

        // Warm cache with stale value — should be invalidated by the job.
        String key = MatchingServiceImpl.CACHE_PREFIX + applicant.getId();
        redis.opsForValue().set(key, "[]");
        assertThat(redis.opsForValue().get(key)).isEqualTo("[]");

        JobParameters params = new JobParametersBuilder()
            .addString("runId", "test-" + ts)
            .addLong("timestamp", System.currentTimeMillis())
            .toJobParameters();
        JobExecution execution = jobLauncher.run(matchingJob, params);
        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        // Row written
        var maybe = matchScoreRepository.findByUserIdAndProjectId(applicant.getId(), project.getId());
        assertThat(maybe).isPresent();
        MatchScore row = maybe.get();
        assertThat(row.getScore()).isGreaterThan(0.0);
        assertThat(row.getTechScore()).isEqualTo(1.0); // overlapping tech -> 1.0

        // Cache invalidated by calculateInternal
        assertThat(redis.opsForValue().get(key)).isNull();

        // Top-N endpoint re-reads and re-caches
        List<MatchRecommendationResponse> top = matchingService.top(applicant.getId(), 20);
        assertThat(top).isNotEmpty();
        assertThat(top.get(0).projectId()).isEqualTo(project.getId());
        assertThat(redis.opsForValue().get(key)).isNotNull();
    }

    private static TechStack newTechStack(String name, TechCategory category) {
        try {
            Constructor<TechStack> ctor = TechStack.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            TechStack ts = ctor.newInstance();
            setField(TechStack.class, ts, "name", name);
            setField(TechStack.class, ts, "category", category);
            return ts;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static UserTechStack newUserTechStack(User user, TechStack ts,
                                                  com.devmatch.domain.user.Proficiency p) {
        try {
            Constructor<UserTechStack> ctor = UserTechStack.class.getDeclaredConstructor();
            ctor.setAccessible(true);
            UserTechStack uts = ctor.newInstance();
            setField(UserTechStack.class, uts, "user", user);
            setField(UserTechStack.class, uts, "techStack", ts);
            setField(UserTechStack.class, uts, "proficiency", p);
            return uts;
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setField(Class<?> clazz, Object target, String name, Object value)
            throws ReflectiveOperationException {
        Field f = clazz.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}
