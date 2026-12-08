package com.zhihu.android.app.feed.util;

/** Test-only host-shaped fixture; never packaged into the module APK. */
public class FeedAutoRefreshManager {
    public interface AutoCallback {}
    public abstract static class AutoJob {}

    public void tryRefresh(long timestamp, int cause, AutoCallback callback, AutoJob job) {}
    public void refresh(boolean manual) {}
    public Object fetchFeed(Object params) { return new Object(); }
    public void postRefreshSucceed(Object response) {}
    public void loadMore() {}
}
