package com.shatyuka.zhiliao.compat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * Fail-closed identification of the auto-refresh scheduler.
 *
 * IMPORTANT: This never recognizes ordinary refresh(), fetchFeed(),
 * pagination, postRefreshSucceed(), nor any method on a feed Fragment.
 */
public final class FeedRefreshPolicy {
    private FeedRefreshPolicy() {}

    public static boolean isVerifiedAutoScheduler(Method method) {
        if (method == null
                || !"com.zhihu.android.app.feed.util.FeedAutoRefreshManager"
                        .equals(method.getDeclaringClass().getName())
                || !"tryRefresh".equals(method.getName())
                || method.getReturnType() != void.class)
            return false;
        Class<?>[] args = method.getParameterTypes();
        return args.length == 4 && args[0] == long.class
                && args[1] == int.class && args[2].isInterface()
                && Modifier.isAbstract(args[3].getModifiers());
    }
}
