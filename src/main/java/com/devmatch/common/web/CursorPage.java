package com.devmatch.common.web;

import java.util.List;
import java.util.function.Function;

public record CursorPage<T>(List<T> items, String nextCursor, boolean hasNext) {

    /**
     * Build a cursor page from a fetched list.
     *
     * Caller is expected to fetch {@code limit + 1} items. If the extra item is present,
     * it is trimmed off, {@code hasNext} is true, and {@code nextCursor} is extracted
     * from the last item of the returned page.
     */
    public static <T> CursorPage<T> of(List<T> fetched, Function<T, String> cursorExtractor, int limit) {
        if (fetched == null || fetched.isEmpty()) {
            return new CursorPage<>(List.of(), null, false);
        }
        boolean hasNext = fetched.size() > limit;
        List<T> items = hasNext ? List.copyOf(fetched.subList(0, limit)) : List.copyOf(fetched);
        String nextCursor = hasNext ? cursorExtractor.apply(items.get(items.size() - 1)) : null;
        return new CursorPage<>(items, nextCursor, hasNext);
    }
}
