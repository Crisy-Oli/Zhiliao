package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

public class LaunchAd implements IHook {
    static Class<?> AdNetworkManager;

    static Method isShowLaunchAd;

    @Override
    public String getName() {
        return "去启动页广告";
    }

    @Override
    public void init(final ClassLoader classLoader) throws Throwable {
        if (Helper.versionCode == 41910) {
            isShowLaunchAd = resolve41910Policy(classLoader.loadClass("com.zhihu.android.app.util.t7"));
            return;
        }
        AdNetworkManager = Helper.findClass(classLoader, "com.zhihu.android.sdk.launchad.",
                (Class<?> clazz) -> clazz.getDeclaredField("c").getType().getName().startsWith("okhttp3."));
        if (AdNetworkManager == null) {
            throw new ClassNotFoundException("com.zhihu.android.sdk.launchad.AdNetworkManager");
        }
        Helper.findClass(classLoader, "com.zhihu.android.app.util.", 1, 10,
                (Class<?> LaunchAdHelper) -> {
                    isShowLaunchAd = LaunchAdHelper.getMethod("isShowLaunchAd");
                    return true;
                });
        if (isShowLaunchAd == null)
            throw new NoSuchMethodException("com.zhihu.android.app.util.LaunchAdHelper.isShowLaunchAd()");
    }

    static Method resolve41910Policy(Class<?> owner) throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod("isShowLaunchAd");
        if (method.getReturnType() != boolean.class || Modifier.isStatic(method.getModifiers())
                || Modifier.isAbstract(method.getModifiers())) {
            throw new NoSuchMethodException("expected instance isShowLaunchAd()Z");
        }
        return method;
    }

    @Override
    public void hook() throws Throwable {
        if (Helper.versionCode == 41910) {
            XposedBridge.hookMethod(isShowLaunchAd, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    // Preserve the original helper's one-shot bookkeeping.
                    if (!param.hasThrowable() && Helper.prefs.getBoolean("switch_mainswitch", false)
                            && Helper.prefs.getBoolean("switch_launchad", true)) {
                        param.setResult(false);
                    }
                }
            });
            return;
        }
        XposedBridge.hookMethod(isShowLaunchAd, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_launchad", true))
                    param.setResult(false);
            }
        });
        XposedHelpers.findAndHookMethod(AdNetworkManager, "a", int.class, long.class, long.class, String.class, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_launchad", true)) {
                    param.setResult("");
                }
            }
        });
    }
}
