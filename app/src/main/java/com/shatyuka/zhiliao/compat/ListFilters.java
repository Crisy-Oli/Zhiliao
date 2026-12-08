package com.shatyuka.zhiliao.compat;

import java.util.ArrayList;
import java.util.Iterator;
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
}
