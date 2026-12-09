package com.shatyuka.zhiliao.hooks;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

final class RefreshBinding {
    static final String OWNER = "com.zhihu.android.app.feed.util.FeedAutoRefreshManager";
    private RefreshBinding() {}

    // The audited 41812 DEX logs "tryRefresh refreshType:" in this method and
    // invokes only the manager's automatic callback after the interval check.
    // Signatures alone are not sufficient to authorize hooks on other builds.
    static Method resolve(int versionCode, Class<?> owner) {
        if (versionCode != 41812 || owner == null || !OWNER.equals(owner.getName()))
            return null;
        Method match = null;
        for (Method method : owner.getDeclaredMethods()) {
            int mods = method.getModifiers();
            if (!Modifier.isPrivate(mods) || Modifier.isStatic(mods)
                    || !method.getName().equals("E") || method.getReturnType() != void.class)
                continue;
            Class<?>[] p = method.getParameterTypes();
            if (p.length == 4 && p[0] == long.class && p[1] == int.class
                    && p[2].getName().equals("gx1.l") && p[3].getName().equals("rb0.m")) {
                if (match != null) return null;
                match = method;
            }
        }
        return match;
    }
}
