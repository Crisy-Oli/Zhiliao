package com.shatyuka.zhiliao.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Find Jackson *response* converters by shape, not by one version's obfuscated
 * package. The ObjectReader anchor intentionally rejects request-body converters.
 */
public final class JacksonConverters {
    private JacksonConverters() {}

    private static final String[] KNOWN = {
            "com.zhihu.android.net.converter.b",  // Zhihu 11.18+
            "retrofit2.converter.jackson.c",
            "com.zhihu.android.net.c.b",         // Zhihu 11.16
            "retrofit2.b.a.c",
            "com.zhihu.android.net.b.b",
            "com.zhihu.android.net.d.b",
            "com.zhihu.android.c3.f.c",
            "com.zhihu.android.e3.f.b",
            "retrofit2.p.a.c",
            "j.b.a.c"
    };

    private static final String[] SEARCH_PREFIXES = {
            "com.zhihu.android.net.converter.",
            "retrofit2.converter.jackson.",
            "com.zhihu.android.net.c.",
            "retrofit2.b.a.",
            "com.zhihu.android.net.d."
    };

    private static boolean isResponseConverter(Class<?> type) {
        boolean hasReader = false;
        for (Field field : type.getDeclaredFields()) {
            if ("com.fasterxml.jackson.databind.ObjectReader"
                    .equals(field.getType().getName())) {
                hasReader = true;
                break;
            }
        }
        if (!hasReader)
            return false;
        try {
            Method method = type.getMethod("convert", Object.class);
            return method.getReturnType() == Object.class;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    public static List<Method> find(ClassLoader loader) {
        LinkedHashSet<Method> results = new LinkedHashSet<>();
        for (String name : KNOWN) {
            try {
                Class<?> candidate = loader.loadClass(name);
                if (isResponseConverter(candidate))
                    results.add(candidate.getMethod("convert", Object.class));
            } catch (ClassNotFoundException | NoClassDefFoundError | NoSuchMethodException ignored) {
            }
        }

        // Name-independent fallback, only in narrow known converter packages.
        // Skip it when both Zhihu's adapter and Retrofit's standard converter
        // have been found. The fallback only runs at feature initialization.
        if (results.size() < 2) {
            for (String prefix : SEARCH_PREFIXES) {
                Class<?> found = CompatClassFinder.find(loader, prefix, null, 78,
                        JacksonConverters::isResponseConverter);
                if (found != null) {
                    try {
                        results.add(found.getMethod("convert", Object.class));
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            }
        }
        return new ArrayList<>(results);
    }
}
