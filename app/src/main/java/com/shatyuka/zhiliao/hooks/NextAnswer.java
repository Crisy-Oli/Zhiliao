package com.shatyuka.zhiliao.hooks;

import android.view.View;

import com.shatyuka.zhiliao.Helper;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Removes next-answer affordances without intercepting every View in Zhihu.
 * Hooks on View.setVisibility()/ViewGroup.addView() are intentionally forbidden:
 * those hot-path methods are unrelated to the target feature.
 */
public class NextAnswer implements IHook {
    private static Class<?> mainNextView;
    private static Class<?> shortNextView;
    private static Class<?> popupNextButton;

    @Override
    public String getName() {
        return "移除下一个回答按钮";
    }

    private static boolean enabled() {
        return Helper.prefs != null && Helper.prefs.getBoolean("switch_mainswitch", false)
                && Helper.prefs.getBoolean("switch_nextanswer", false);
    }

    private static Class<?> optional(ClassLoader loader, String name) {
        try {
            return loader.loadClass(name);
        } catch (ClassNotFoundException | LinkageError ignored) {
            return null;
        }
    }

    @Override
    public void init(ClassLoader loader) {
        if (!enabled())
            return;
        mainNextView = optional(loader, "com.zhihu.android.mix.widget.NextContentAnimationView");
        shortNextView = optional(loader,
                "com.zhihu.android.mixshortcontainer.function.next.NextContentAnimationView");
        popupNextButton = optional(loader,
                "com.zhihu.android.feature.short_container_feature.ui.widget.next.PopupMenuNextButton");
    }

    private static void hideTarget(Class<?> clazz) {
        if (clazz == null || !View.class.isAssignableFrom(clazz))
            return;
        XC_MethodHook hide = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (enabled() && param.thisObject instanceof View) {
                    ((View) param.thisObject).setVisibility(View.GONE);
                }
            }
        };
        // Both target classes override onAttachedToWindow() in Zhihu 11.18.0.
        // Lifecycle callbacks are much less frequent than global visibility operations.
        try {
            Method onAttach = clazz.getDeclaredMethod("onAttachedToWindow");
            XposedBridge.hookMethod(onAttach, hide);
        } catch (NoSuchMethodException ignored) {
            XposedBridge.log("[Zhiliao] Target next-answer view has no onAttachedToWindow: "
                    + clazz.getName());
        }

        // Both versions implement init() and can show the button there.
        try {
            Method init = clazz.getDeclaredMethod("init");
            if (init.getReturnType() == void.class)
                XposedBridge.hookMethod(init, hide);
        } catch (NoSuchMethodException ignored) {
        }
    }

    @Override
    public void hook() {
        if (!enabled())
            return;

        if (Helper.AnswerPagerFragment != null) {
            try {
                XposedHelpers.findAndHookMethod(Helper.AnswerPagerFragment, "setupNextAnswerBtn",
                        XC_MethodReplacement.returnConstant(null));
            } catch (NoSuchMethodError ignored) {
                XposedBridge.log("[Zhiliao] Optional pager next-answer setup unavailable");
            }
        }

        hideTarget(mainNextView);
        if (shortNextView != mainNextView)
            hideTarget(shortNextView);

        if (popupNextButton != null && View.class.isAssignableFrom(popupNextButton)) {
            XposedBridge.hookAllConstructors(popupNextButton, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (enabled()) {
                        View view = (View) param.thisObject;
                        view.setVisibility(View.GONE);
                        view.setScaleX(0f);
                        view.setScaleY(0f);
                    }
                }
            });
        }
    }
}
