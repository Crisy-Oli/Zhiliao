package com.shatyuka.zhiliao.compat;

import java.util.ArrayList;
import java.util.List;

/**
 * Non-mutating, copy-on-write list exclusion. Preserves the original reference
 * if no matching entries are found; safe for read-only input lists.
 */
public final class ListFilters {
    private ListFilters() {}

    public static List<?> withoutType(List<?> original, Class<?> excluded) {
        if (original == null || original.isEmpty() || excluded == null)
            return original;

        ArrayList<Object> filtered = null;
        for (int i = 0; i < original.size(); i++) {
            Object item = original.get(i);
            if (excluded.isInstance(item)) {
                if (filtered == null)
                    filtered = new ArrayList<>(original.subList(0, i));
            } else if (filtered != null) {
                filtered.add(item);
            }
        }
        return filtered == null ? original : filtered;
    }
}
