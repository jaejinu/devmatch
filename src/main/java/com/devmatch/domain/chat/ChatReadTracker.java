package com.devmatch.domain.chat;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 기반 읽음 커서 트래커.
 * 키 형식: {@code read:{roomId}:{userId}} → {@code lastReadMessageId (String)}.
 * 값은 monotonic (뒤로 가지 않음).
 */
@Component
@RequiredArgsConstructor
public class ChatReadTracker {

    static final String KEY_PREFIX = "read:";

    private final StringRedisTemplate redis;

    public void mark(Long roomId, Long userId, Long messageId) {
        if (roomId == null || userId == null || messageId == null) {
            return;
        }
        String key = key(roomId, userId);
        String current = redis.opsForValue().get(key);
        long currentVal = current == null ? -1L : safeParse(current);
        if (messageId > currentVal) {
            redis.opsForValue().set(key, Long.toString(messageId));
        }
    }

    public Long getLastRead(Long roomId, Long userId) {
        if (roomId == null || userId == null) {
            return null;
        }
        String v = redis.opsForValue().get(key(roomId, userId));
        return v == null ? null : safeParse(v);
    }

    /**
     * 방의 모든 참가자 키를 스캔하여, 해당 messageId 이상 읽은 userId 집합을 돌려준다.
     * 팀 채팅 규모(≤ 수십명)에 맞춘 O(n) 구현.
     */
    public Set<Long> participantsReadAtLeast(Long roomId, Long messageId) {
        if (roomId == null || messageId == null) {
            return Collections.emptySet();
        }
        String pattern = KEY_PREFIX + roomId + ":*";
        Set<Long> result = new HashSet<>();
        ScanOptions options = ScanOptions.scanOptions().match(pattern).count(100).build();
        try (Cursor<byte[]> cursor = redis.getConnectionFactory().getConnection().scan(options)) {
            while (cursor.hasNext()) {
                String key = new String(cursor.next());
                String value = redis.opsForValue().get(key);
                if (value == null) {
                    continue;
                }
                long lastRead = safeParse(value);
                if (lastRead >= messageId) {
                    Long userId = parseUserId(key);
                    if (userId != null) {
                        result.add(userId);
                    }
                }
            }
        }
        return result;
    }

    private static String key(Long roomId, Long userId) {
        return KEY_PREFIX + roomId + ":" + userId;
    }

    private static long safeParse(String v) {
        try {
            return Long.parseLong(v);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static Long parseUserId(String key) {
        int lastColon = key.lastIndexOf(':');
        if (lastColon < 0 || lastColon == key.length() - 1) {
            return null;
        }
        try {
            return Long.parseLong(key.substring(lastColon + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
