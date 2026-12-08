package com.shatyuka.zhiliao;

import android.annotation.SuppressLint;
import android.app.Application;
import android.content.Context;
import android.widget.Toast;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage, IXposedHookZygoteInit {
    static String modulePath;
    private static final AtomicBoolean applicationInitialized = new AtomicBoolean(false);

    private native void initNative();

    @SuppressLint("UnsafeDynamicallyLoadedCode")
    private void tryLoadNative(boolean showLog) {
        if (modulePath == null || modulePath.lastIndexOf('/') < 0) {
            if (showLog)
                XposedBridge.log("[Zhiliao] Cannot locate module native library");
            return;
        }
        String path = modulePath.substring(0, modulePath.lastIndexOf('/'));
        String[] libs = {
                path + "/lib/arm64/libzhiliao.so",
                path + "/lib/arm/libzhiliao.so",
                modulePath + "!/lib/arm64-v8a/libzhiliao.so",
                modulePath + "!/lib/armeabi-v7a/libzhiliao.so"
        };

        for (String lib : libs) {
            try {
                System.load(lib);
                initNative();
                return;
            } catch (Throwable ignored) {
            }
        }

        if (showLog)
            XposedBridge.log("[Zhiliao] 知了native模块加载失败");
    }

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) {
        if (Helper.hookPackage.equals(lpparam.packageName)) {
            boolean isMainProcess = Helper.hookPackage.equals(lpparam.processName);
            try {
                Context systemContext = (Context) XposedHelpers.callMethod(
                        XposedHelpers.callStaticMethod(
                                XposedHelpers.findClass("android.app.ActivityThread", lpparam.classLoader),
                                "currentActivityThread"),
                        "getSystemContext");
                if (systemContext != null && !Helper.checkSignature(systemContext)) {
                    tryLoadNative(isMainProcess);
                    Helper.officialZhihu = false;
                }
            } catch (Throwable e) {
                XposedBridge.log("[Zhiliao] Signature probe unavailable; continuing safely");
                XposedBridge.log(e);
            }

            if (!isMainProcess)
                return;

            try {
                XposedBridge.hookAllConstructors(lpparam.classLoader.loadClass("com.tencent.tinker.loader.app.TinkerApplication"), new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        param.args[0] = 0;
                    }
                });
            } catch (ClassNotFoundException ignored) {
            }

            XposedHelpers.findAndHookMethod(android.app.Instrumentation.class, "callApplicationOnCreate", Application.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.args[0] instanceof Application)
                            || !applicationInitialized.compareAndSet(false, true))
                        return;
                    try {
                        Helper.context = ((Application) param.args[0]).getApplicationContext();
                        if (!Helper.init(lpparam.classLoader)) {
                            String version = Helper.packageInfo == null
                                    ? "unknown" : Helper.packageInfo.versionName;
                            Helper.toast("知了初始化失败，目标知乎版本: " + version,
                                    Toast.LENGTH_SHORT);
                            return;
                        }
                        Hooks.init(lpparam.classLoader);
                        if (Helper.prefs != null
                                && !Helper.prefs.getBoolean("switch_mainswitch", false))
                            Helper.toast("知了加载成功，请到设置页面开启功能。", Toast.LENGTH_LONG);
                    } catch (Throwable e) {
                        XposedBridge.log("[Zhiliao] Initialization failure isolated from Zhihu");
                        XposedBridge.log(e);
                    }
                }
            });

            XposedHelpers.findAndHookMethod(File.class, "exists", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    File file = (File) param.thisObject;
                    if (file.getName().equals(".allowXposed")) {
                        param.setResult(true);
                    }
                }
            });
        }
    }

    @Override
    public void initZygote(StartupParam startupParam) throws Throwable {
        modulePath = startupParam.modulePath;
        Helper.modRes = Helper.getModuleRes(startupParam.modulePath);
    }
}
