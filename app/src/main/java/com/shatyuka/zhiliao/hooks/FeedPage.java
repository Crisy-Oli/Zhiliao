package com.shatyuka.zhiliao.hooks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Only filters confirmed ads in a mixed page; does not synthesize an empty page. */
final class FeedPage {
    private FeedPage() {}

    static List<?> filter(List<?> page, Class<?> adType) {
        if (page == null || adType == null || page.isEmpty())
            return page;

        Iterator<?> remaining = page.iterator();
        int prefixSize = 0;
        while (remaining.hasNext()) {
            if (isAd(remaining.next(), adType))
                return filterMixed(page, adType, prefixSize, remaining);
            prefixSize++;
        }
        return page;
    }

    private static boolean isAd(Object entry, Class<?> adType) {
        return entry != null && entry.getClass() == adType;
    }

    private static List<?> filterMixed(List<?> page, Class<?> adType, int prefixSize,
                                      Iterator<?> remaining) {
        ArrayList<Object> kept = null;
        if (prefixSize > 0) {
            kept = new ArrayList<>(prefixSize);
            Iterator<?> prefix = page.iterator();
            for (int i = 0; i < prefixSize; i++)
                kept.add(prefix.next());
        }
        while (remaining.hasNext()) {
            Object entry = remaining.next();
            if (!isAd(entry, adType)) {
                if (kept == null) kept = new ArrayList<>();
                kept.add(entry);
            }
        }
        return kept == null ? page : kept;
    }
}
