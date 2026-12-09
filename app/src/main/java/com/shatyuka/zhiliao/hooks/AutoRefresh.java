package com.shatyuka.zhiliao.hooks;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public final class AutoRefresh implements IHook {
    private Method automaticEntry;

    @Override public String getName() {
        return "禁止自动刷新";
    }

    private static boolean enabled() {
        return Helper.prefs != null && Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_autorefresh", false);
    }

    @Override public void init(ClassLoader loader) {
        automaticEntry = null;
        if (!enabled() || Helper.packageInfo == null)
            return;
        try {
            Class<?> manager = loader.loadClass(RefreshBinding.OWNER);
            automaticEntry = RefreshBinding.resolve(Helper.packageInfo.versionCode, manager);
        } catch (ClassNotFoundException | LinkageError ignored) {
            // Incompatible host: leave all refresh paths to Zhihu.
        }
        if (automaticEntry == null)
            XposedBridge.log("[Zhiliao] No confirmed auto-refresh entry for this host build.");
    }

    @Override public void hook() {
        if (automaticEntry == null)
            return;
        XposedBridge.hookMethod(automaticEntry, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam param) {
                if (enabled()) param.setResult(null);
            }
        });
    }
}
