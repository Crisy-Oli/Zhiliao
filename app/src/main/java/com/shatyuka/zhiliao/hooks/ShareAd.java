package com.shatyuka.zhiliao.hooks;

import android.view.View;

import com.shatyuka.zhiliao.Helper;
import com.shatyuka.zhiliao.compat.MethodShapes;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

public class ShareAd implements IHook {
    static Method showShareAd;

    @Override
    public String getName() {
        return "去分享广告";
    }

    @Override
    public void init(ClassLoader classLoader) throws Throwable {
        Class<?> ShareFragment = classLoader.loadClass(
                "com.zhihu.android.library.sharecore.fragment.ShareFragment");
        showShareAd = MethodShapes.uniqueExact(ShareFragment, void.class, View.class);
        if (showShareAd == null)
            throw new NoSuchMethodException("com.zhihu.android.library.sharecore.fragment.ShareFragment.showShareAd()");
    }

    @Override
    public void hook() throws Throwable {
        XposedBridge.hookMethod(showShareAd, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Helper.prefs.getBoolean("switch_mainswitch", false) && Helper.prefs.getBoolean("switch_sharead", true))
                    param.setResult(null);
            }
        });
    }
}
