package com.shatyuka.zhiliao.compat;

import java.util.List;

/**
 * Filtering that preserves refresh and pagination invariants.
 *
 * A nonempty server page must not become an empty adapter insertion solely
 * because every item was recognized as an ad. The host's cursor advancement
 * and UI loading-completion semantics are unknown, so the original page is
 * retained in this edge case rather than fabricating an end-of-feed.
 */
public final class FeedBatchFilter {
    private FeedBatchFilter() {}

    public static List<?> withoutAdsSafely(List<?> original, Class<?> adType) {
        List<?> filtered = ListFilters.withoutType(original, adType);
        if (original != null && !original.isEmpty()
                && filtered != null && filtered.isEmpty())
            return original;
        return filtered;
    }
}
