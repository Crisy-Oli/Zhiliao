package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class FullScreen implements IHook {
    private static Class<?> legacyEnterLambda;
    private static Method modernEnterAction;

    @Override
    public String getName() {
        return "禁止进入全屏模式";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        if (!Helper.prefs.getBoolean("switch_mainswitch", false)
                || !Helper.prefs.getBoolean("switch_fullscreen", false))
            return;

        String pkg = "com.zhihu.android.feature.short_container_feature.ui.widget.toolbar.clearscreen.";
        try {
            legacyEnterLambda = classLoader.loadClass(pkg + "d$c");
            return;
        } catch (ClassNotFoundException ignored) {
        }
        try {
            legacyEnterLambda = classLoader.loadClass(pkg + "c$c");
            return;
        } catch (ClassNotFoundException ignored) {
        }

        // 11.18.0: c.invoke() -> e.a(e) -> e.i(e) -> e.f().
        // The paired exit path is d.invoke() -> e.b(e) -> e.j(e) -> e.g().
        // Hook only the void enter action. Never suppress the exit action.
        Class<?> controller = classLoader.loadClass(pkg + "e");
        if (controller.isEnum())
            return;
        Method candidate = controller.getDeclaredMethod("f");
        if (candidate.getReturnType() == void.class && candidate.getParameterCount() == 0) {
            candidate.setAccessible(true);
            modernEnterAction = candidate;
        }
    }

    private static boolean enabled() {
        return Helper.prefs != null
                && Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_fullscreen", false);
    }

    @Override
    public void hook() throws Throwable {
        if (modernEnterAction != null) {
            XposedBridge.hookMethod(modernEnterAction, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(null); // void return type
                }
            });
        } else if (legacyEnterLambda != null) {
            XC_MethodHook preventEnter = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (enabled())
                        param.setResult(null);
                }
            };
            try {
                XposedHelpers.findAndHookMethod(legacyEnterLambda, "a", preventEnter);
            } catch (NoSuchMethodError ignored) {
                // A Kotlin invoke() returns Unit, never force a null result here.
                // Leave unknown return types alone rather than corrupting navigation.
                XposedBridge.log("[Zhiliao] Clear-screen enter action not hookable safely");
            }
        }
    }
}
