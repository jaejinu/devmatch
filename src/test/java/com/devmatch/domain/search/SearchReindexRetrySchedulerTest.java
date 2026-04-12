package com.devmatch.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.devmatch.domain.search.retry.SearchReindexRetryQueue;
import com.devmatch.domain.search.retry.SearchReindexRetryScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Exercises queue → scheduler interaction with a real Redis container, but a
 * mocked {@link ProjectSearchService} so we can simulate transient + terminal failures.
 */
class SearchReindexRetrySchedulerTest {

    @SuppressWarnings("resource")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
        .withExposedPorts(6379);

    private static StringRedisTemplate redisTemplate;
    private static LettuceConnectionFactory connectionFactory;

    private SearchReindexRetryQueue queue;
    private ProjectSearchService projectSearchService;
    private SearchReindexRetryScheduler scheduler;

    @BeforeAll
    static void startContainer() {
        REDIS.start();
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
    }

    @BeforeEach
    void setup() {
        // Fresh state each test
        redisTemplate.delete(SearchReindexRetryQueue.QUEUE_KEY);
        redisTemplate.delete(SearchReindexRetryQueue.ATTEMPTS_KEY);
        queue = new SearchReindexRetryQueue(redisTemplate);
        projectSearchService = mock(ProjectSearchService.class);
        scheduler = new SearchReindexRetryScheduler(queue, projectSearchService);
        // Inject maxAttempts=3 via reflection (only non-autowired field)
        try {
            java.lang.reflect.Field f = SearchReindexRetryScheduler.class.getDeclaredField("maxAttempts");
            f.setAccessible(true);
            f.setInt(scheduler, 3);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterEach
    void cleanup() {
        redisTemplate.delete(SearchReindexRetryQueue.QUEUE_KEY);
        redisTemplate.delete(SearchReindexRetryQueue.ATTEMPTS_KEY);
    }

    @Test
    void drain_successfulRetry_clearsAttempts() {
        queue.enqueue(7L);
        doNothing().when(projectSearchService).index(7L);

        scheduler.drain();

        verify(projectSearchService, times(1)).index(7L);
        assertThat(queue.size()).isZero();
        assertThat(queue.getAttempts(7L)).isZero();
    }

    @Test
    void drain_failureReQueues_untilMaxAttempts_thenDiscards() {
        queue.enqueue(42L);
        doThrow(new RuntimeException("still down")).when(projectSearchService).index(42L);

        // Attempt 1
        scheduler.drain();
        assertThat(queue.size()).isEqualTo(1L);
        assertThat(queue.getAttempts(42L)).isEqualTo(1L);

        // Attempt 2
        scheduler.drain();
        assertThat(queue.size()).isEqualTo(1L);
        assertThat(queue.getAttempts(42L)).isEqualTo(2L);

        // Attempt 3 hits the cap — item discarded, counter cleared.
        scheduler.drain();
        assertThat(queue.size()).isZero();
        assertThat(queue.getAttempts(42L)).isZero();

        verify(projectSearchService, times(3)).index(42L);
    }

    @Test
    void drain_emptyQueue_noInteractions() {
        scheduler.drain();
        verify(projectSearchService, never()).index(any());
    }

    @Test
    void enqueue_thenPoll_returnsFifoOrder() {
        queue.enqueue(1L);
        queue.enqueue(2L);
        queue.enqueue(3L);

        assertThat(queue.poll(10)).containsExactly(1L, 2L, 3L);
        assertThat(queue.size()).isZero();
    }

    @Test
    void drain_batchesMultipleIds_processesAll() {
        for (long i = 1; i <= 5; i++) {
            queue.enqueue(i);
        }
        doNothing().when(projectSearchService).index(any());

        scheduler.drain();

        verify(projectSearchService, atLeast(5)).index(any());
        verify(projectSearchService, atLeastOnce()).index(1L);
        verify(projectSearchService, atLeastOnce()).index(5L);
        assertThat(queue.size()).isZero();
    }
}
