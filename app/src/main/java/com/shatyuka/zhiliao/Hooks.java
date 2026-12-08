package com.shatyuka.zhiliao;

import android.widget.Toast;

import com.shatyuka.zhiliao.compat.HookBatch;

import com.shatyuka.zhiliao.hooks.AnswerAd;
import com.shatyuka.zhiliao.hooks.AnswerListAd;
import com.shatyuka.zhiliao.hooks.Article;
import com.shatyuka.zhiliao.hooks.AutoRefresh;
import com.shatyuka.zhiliao.hooks.Cleaner;
import com.shatyuka.zhiliao.hooks.ColorMode;
import com.shatyuka.zhiliao.hooks.CommentAd;
import com.shatyuka.zhiliao.hooks.CustomFilter;
import com.shatyuka.zhiliao.hooks.ExternLink;
import com.shatyuka.zhiliao.hooks.FeedAd;
import com.shatyuka.zhiliao.hooks.FeedTopHotBanner;
import com.shatyuka.zhiliao.hooks.FollowButton;
import com.shatyuka.zhiliao.hooks.HeadZoneBanner;
import com.shatyuka.zhiliao.hooks.Horizontal;
import com.shatyuka.zhiliao.hooks.HotBanner;
import com.shatyuka.zhiliao.hooks.IHook;
import com.shatyuka.zhiliao.hooks.LaunchAd;
import com.shatyuka.zhiliao.hooks.LiveButton;
import com.shatyuka.zhiliao.hooks.MineHybridView;
import com.shatyuka.zhiliao.hooks.NavButton;
import com.shatyuka.zhiliao.hooks.NavRes;
import com.shatyuka.zhiliao.hooks.NextAnswer;
import com.shatyuka.zhiliao.hooks.FullScreen;
import com.shatyuka.zhiliao.hooks.RedDot;
import com.shatyuka.zhiliao.hooks.SearchAd;
import com.shatyuka.zhiliao.hooks.ShareAd;
import com.shatyuka.zhiliao.hooks.StatusBar;
import com.shatyuka.zhiliao.hooks.Tag;
import com.shatyuka.zhiliao.hooks.ThirdPartyLogin;
import com.shatyuka.zhiliao.hooks.VIPBanner;
import com.shatyuka.zhiliao.hooks.WebView;
import com.shatyuka.zhiliao.hooks.ZhihuPreference;

import de.robv.android.xposed.XposedBridge;

public class Hooks {
    static final IHook[] hooks = {
            new ZhihuPreference(),
            new LaunchAd(),
            new CustomFilter(),
            new FeedAd(),
            new AnswerListAd(),
            new CommentAd(),
            new AnswerAd(),
            new ShareAd(),
            new LiveButton(),
            new Horizontal(),
            new NextAnswer(),
            new RedDot(),
            new ExternLink(),
            new VIPBanner(),
            new NavButton(),
            new HotBanner(),
            new ColorMode(),
            new Article(),
            new Tag(),
            new SearchAd(),
            new StatusBar(),
            new ThirdPartyLogin(),
            new NavRes(),
            new WebView(),
            new Cleaner(),
            new FeedTopHotBanner(),
            new HeadZoneBanner(),
            new MineHybridView(),
            new FollowButton(),
            new FullScreen(),
            new AutoRefresh(),
    };

    public static void init(final ClassLoader classLoader) {
        HookBatch.Report report = HookBatch.run(hooks, classLoader, (hook, phase, error) -> {
            XposedBridge.log("[Zhiliao] " + phase + " failed: " + hook.getName());
            XposedBridge.log(error);
        });
        // Completion means no exception; it does not prove that a Hook
        // installed anything or that the user-facing behavior is correct.
        XposedBridge.log("[Zhiliao] Processed " + report.completedWithoutException
                + "/" + report.attempts + " hooks without initialization errors; "
                + "not an on-device functional test");
        java.util.List<HookBatch.Timing> slowest = new java.util.ArrayList<>(report.timings);
        slowest.sort((a, b) -> Long.compare(b.elapsedNanos, a.elapsedNanos));
        StringBuilder perf = new StringBuilder("[Zhiliao] Hook installation ")
                .append(report.totalElapsedNanos / 1_000_000L).append("ms; slowest: ");
        for (int i = 0; i < Math.min(3, slowest.size()); i++) {
            HookBatch.Timing t = slowest.get(i);
            if (i > 0)
                perf.append(", ");
            perf.append(t.feature).append("=")
                    .append(t.elapsedNanos / 1_000_000L).append("ms");
        }
        XposedBridge.log(perf.toString());
        if (!report.failedFeatures.isEmpty() && Helper.prefs != null
                && !Helper.prefs.getBoolean("switch_hidetoast", false)) {
            Helper.toast(report.failedFeatures.size()
                    + " 项功能初始化异常；请检查 LSPosed 日志", Toast.LENGTH_LONG);
        }
    }
}
