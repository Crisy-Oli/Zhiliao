package com.shatyuka.zhiliao.compat;

import java.util.HashSet;
import java.util.Set;

/**
 * Version-independent bounded discovery for classes whose simple names are obfuscated.
 *
 * No application DEX scan is performed at runtime. Known symbols take the fast path,
 * then both common short-name encodings are searched with an explicit finite budget.
 */
public final class CompatClassFinder {
    private CompatClassFinder() {}

    public interface Matcher {
        boolean matches(Class<?> clazz) throws Exception;
    }

    /** Excel-style letters: a ... z, aa ... az, ba ... */
    public static String letters(int index) {
        if (index < 0)
            throw new IllegalArgumentException("negative index");
        StringBuilder value = new StringBuilder();
        do {
            value.insert(0, (char) ('a' + index % 26));
            index = index / 26 - 1;
        } while (index >= 0);
        return value.toString();
    }

    /** Modern short-name scheme: a ... z, a0 ... z0, a1 ... z1. */
    public static String numbered(int index) {
        if (index < 0)
            throw new IllegalArgumentException("negative index");
        StringBuilder value = new StringBuilder();
        value.append((char) ('a' + index % 26));
        if (index >= 26)
            value.append(index / 26 - 1);
        return value.toString();
    }

    public static Class<?> find(ClassLoader loader, String prefix,
                                String[] preferred, int candidateCount,
                                Matcher matcher) {
        if (loader == null || prefix == null || matcher == null
                || candidateCount < 0 || candidateCount > 4096)
            throw new IllegalArgumentException("invalid discovery parameters");

        Set<String> tried = new HashSet<>();
        if (preferred != null) {
            for (String name : preferred) {
                if (name != null && tried.add(name)) {
                    Class<?> match = tryLoad(loader, name, matcher);
                    if (match != null)
                        return match;
                }
            }
        }
        for (int index = 0; index < candidateCount; index++) {
            String first = prefix + letters(index);
            if (tried.add(first)) {
                Class<?> found = tryLoad(loader, first, matcher);
                if (found != null)
                    return found;
            }
            String second = prefix + numbered(index);
            if (tried.add(second)) {
                Class<?> found = tryLoad(loader, second, matcher);
                if (found != null)
                    return found;
            }
        }
        return null;
    }

    private static Class<?> tryLoad(ClassLoader loader, String name, Matcher matcher) {
        try {
            Class<?> candidate = loader.loadClass(name);
            return matcher.matches(candidate) ? candidate : null;
        } catch (ClassNotFoundException | NoClassDefFoundError ignored) {
            return null;
        } catch (Exception e) {
            // A candidate's reflection can fail; do not abort discovery.
            return null;
        }
    }
}
