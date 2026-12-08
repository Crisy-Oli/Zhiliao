package com.shatyuka.zhiliao.compat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.RandomAccess;

/**
 * Non-mutating, copy-on-write list exclusion. Preserves the original reference
 * if no matching entries are found; safe for read-only input lists.
 */
public final class ListFilters {
    private ListFilters() {}

    public static List<?> withoutType(List<?> original, Class<?> excluded) {
        if (original == null || original.isEmpty() || excluded == null)
            return original;
        if (original instanceof RandomAccess)
            return filterRandomAccess(original, excluded);

        ArrayList<Object> filtered = null;
        int i = 0;
        for (Object item : original) {
            if (excluded.isInstance(item)) {
                if (filtered == null) {
                    filtered = new ArrayList<>();
                    Iterator<?> prefix = original.iterator();
                    for (int j = 0; j < i; j++)
                        filtered.add(prefix.next());
                }
            } else if (filtered != null) {
                filtered.add(item);
            }
            i++;
        }
        return filtered == null ? original : filtered;
    }

    // Preserve the original fast path for Android's customary array-backed lists.
    private static List<?> filterRandomAccess(List<?> original, Class<?> excluded) {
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
