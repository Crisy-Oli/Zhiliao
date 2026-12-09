package com.shatyuka.zhiliao.hooks;

import java.util.ArrayList;
import java.util.List;

/** Only filters confirmed ads in a mixed page; does not synthesize an empty page. */
final class FeedPage {
    private FeedPage() {}

    static List<?> filter(List<?> page, Class<?> adType) {
        if (page == null || adType == null || page.isEmpty())
            return page;

        int firstAd = 0;
        for (Object item : page) {
            if (item != null && item.getClass() == adType) {
                ArrayList<Object> kept = new ArrayList<>();
                int index = 0;
                for (Object entry : page) {
                    if (index++ < firstAd || entry == null || entry.getClass() != adType)
                        kept.add(entry);
                }
                return kept.isEmpty() ? page : kept;
            }
            firstAd++;
        }
        return page;
    }
}
