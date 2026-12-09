package com.shatyuka.zhiliao;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** CI diagnostic only. Reads no item values, never changes parameters or return values. */
final class LabFeedObserver {
    private static final String TAG = "ZhLabFeed";
    private static final String OWNER = "com.zhihu.android.app.ui.fragment.paging.BasePagingFragment";

    static void install(ClassLoader loader, int build) {
        if (build != 41812 && build != 41910) return;
        try {
            Class<?> type = loader.loadClass(OWNER);
            Class<?> page = loader.loadClass("com.zhihu.android.api.model.ZHObjectList");
            Method view = type.getMethod("getView");
            Method refresh = type.getDeclaredMethod("postRefreshSucceed", page);
            Method insert = type.getDeclaredMethod("insertDataRangeToList", int.class, List.class);
            if (view.getReturnType() != View.class || refresh.getReturnType() != void.class
                    || insert.getReturnType() != void.class) return;
            XposedBridge.hookMethod(refresh, trace("refresh_returned", view));
            XposedBridge.hookMethod(insert, trace("insert_returned", view));
            Log.i(TAG, "observer_installed");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Log.i(TAG, "observer_unavailable " + e.getClass().getSimpleName());
        }
    }

    private static XC_MethodHook trace(String label, Method view) {
        return new XC_MethodHook(10000) {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                try {
                    View root = (View) view.invoke(p.thisObject);
                    if (root == null) return;
                    int id = root.getResources().getIdentifier("recycler", "id", "com.zhihu.android");
                    if (id == 0) return;
                    View list = root.findViewById(id);
                    if (list == null || !list.isShown() || !list.getGlobalVisibleRect(new Rect())) return;
                    int feed = root.getResources().getIdentifier("feed_content_container", "id", "com.zhihu.android");
                    if (feed == 0) return;
                    ViewParent host = list.getParent();
                    for (; host instanceof View; host = host.getParent()) {
                        if (((View) host).getId() != feed) continue;
                        if (p.args.length == 2 && p.args[0] instanceof Integer && p.args[1] instanceof List) {
                            Log.i(TAG, label + " start=" + p.args[0] + " count=" + ((List<?>) p.args[1]).size());
                        } else {
                            Log.i(TAG, label);
                        }
                        break;
                    }
                } catch (ReflectiveOperationException | RuntimeException ignored) {
                    // No evidence if the visible view cannot be positively identified.
                }
            }
        };
    }

}
