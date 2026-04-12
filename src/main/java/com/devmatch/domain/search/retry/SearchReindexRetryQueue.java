package com.devmatch.domain.search.retry;

import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis-backed retry queue for failed project re-index attempts.
 * <ul>
 *   <li>{@code LIST search:reindex:retry} — FIFO pending project ids (string).</li>
 *   <li>{@code HASH search:reindex:retry:attempts} — per-id attempt counter.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SearchReindexRetryQueue {

    public static final String QUEUE_KEY = "search:reindex:retry";
    public static final String ATTEMPTS_KEY = "search:reindex:retry:attempts";

    private final StringRedisTemplate redisTemplate;

    public void enqueue(Long projectId) {
        if (projectId == null) {
            return;
        }
        redisTemplate.opsForList().rightPush(QUEUE_KEY, projectId.toString());
    }

    /** Pop up to {@code max} ids from the head of the queue (oldest first). */
    public List<Long> poll(int max) {
        List<Long> out = new ArrayList<>();
        for (int i = 0; i < Math.max(max, 0); i++) {
            String v = redisTemplate.opsForList().leftPop(QUEUE_KEY);
            if (v == null) {
                break;
            }
            try {
                out.add(Long.valueOf(v));
            } catch (NumberFormatException e) {
                log.warn("Invalid projectId in retry queue, skipping: {}", v);
            }
        }
        return out;
    }

    public long size() {
        Long s = redisTemplate.opsForList().size(QUEUE_KEY);
        return s == null ? 0L : s;
    }

    /** @return new attempt count for the given id (post-increment). */
    public long incrementAttempts(Long projectId) {
        if (projectId == null) {
            return 0L;
        }
        Long v = redisTemplate.opsForHash().increment(ATTEMPTS_KEY, projectId.toString(), 1L);
        return v == null ? 0L : v;
    }

    public void clearAttempts(Long projectId) {
        if (projectId == null) {
            return;
        }
        redisTemplate.opsForHash().delete(ATTEMPTS_KEY, projectId.toString());
    }

    public long getAttempts(Long projectId) {
        if (projectId == null) {
            return 0L;
        }
        Object v = redisTemplate.opsForHash().get(ATTEMPTS_KEY, projectId.toString());
        if (v == null) {
            return 0L;
        }
        try {
            return Long.parseLong(v.toString());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
