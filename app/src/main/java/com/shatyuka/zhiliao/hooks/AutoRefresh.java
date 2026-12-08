package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/**
 * Prevents only the *explicit* automatic refresh scheduler.
 *
 * Manual pull-to-refresh, pagination, refresh completion and feed network calls
 * MUST remain completely under the host application's control. The legacy
 * implementation intercepted all four, including null-nextUrl first-page
 * requests and repeat success callbacks. Both can strand refresh spinners.
 *
 * Unknown/obfuscated schedulers are left untouched (fail open): never infer
 * an "automatic" method from a loose signature match.
 */
public final class AutoRefresh implements IHook {
    private Method scheduler;

    @Override
    public String getName() {
        return "禁止自动刷新";
    }

    private static boolean enabled() {
        return Helper.prefs != null
                && Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_autorefresh", false);
    }

    /**
     * A scheduler is safe to intercept only if its *owning class*, public name,
     * return type and four argument shapes all match. A method with the same
     * signature on a feed fragment is not sufficient evidence.
     */
    static Method findVerifiedScheduler(Class<?> manager) {
        if (manager == null
                || !"com.zhihu.android.app.feed.util.FeedAutoRefreshManager"
                        .equals(manager.getName()))
            return null;
        Method candidate = null;
        for (Method method : manager.getDeclaredMethods()) {
            Class<?>[] args = method.getParameterTypes();
            if (!"tryRefresh".equals(method.getName())
                    || method.getReturnType() != void.class
                    || args.length != 4
                    || args[0] != long.class || args[1] != int.class
                    || !args[2].isInterface()
                    || !Modifier.isAbstract(args[3].getModifiers()))
                continue;
            if (candidate != null)
                return null; // Ambiguous; never guess a critical feed hook.
            candidate = method;
        }
        return candidate;
    }

    @Override
    public void init(ClassLoader loader) {
        scheduler = null;
        if (!enabled())
            return;
        try {
            scheduler = findVerifiedScheduler(loader.loadClass(
                    "com.zhihu.android.app.feed.util.FeedAutoRefreshManager"));
        } catch (ClassNotFoundException | LinkageError ignored) {
            // A renamed automatic scheduler cannot jeopardize manual refresh.
        }
        if (scheduler == null) {
            XposedBridge.log("[Zhiliao] AutoRefresh: scheduler unverified; "
                    + "feature safely inactive to protect manual pull-to-refresh");
        }
    }

    @Override
    public void hook() {
        if (!enabled() || scheduler == null)
            return;
        XposedBridge.hookMethod(scheduler, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (enabled()) {
                    // The verified scheduler has a void return type.
                    // Never intercept refresh(), fetchFeed(), callbacks or gestures.
                    param.setResult(null);
                }
            }
        });
    }
}
