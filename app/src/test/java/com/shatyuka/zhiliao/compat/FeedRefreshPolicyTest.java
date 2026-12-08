package com.shatyuka.zhiliao.compat;

import com.zhihu.android.app.feed.util.FeedAutoRefreshManager;
import org.junit.Test;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

/** Regression for: no pull-down, permanent spinner, no upward pagination. */
public class FeedRefreshPolicyTest {
    static class SameShapeButNotAuto {
        public interface Callback {}
        public abstract static class Job {}
        public void tryRefresh(long now, int cause, Callback callback, Job job) {}
    }

    @Test
    public void onlyVerifiedAutoSchedulerCanBeSuppressed() throws Exception {
        Class<?> manager = FeedAutoRefreshManager.class;
        Method scheduler = manager.getDeclaredMethod("tryRefresh",
                long.class, int.class,
                FeedAutoRefreshManager.AutoCallback.class,
                FeedAutoRefreshManager.AutoJob.class);
        assertTrue(FeedRefreshPolicy.isVerifiedAutoScheduler(scheduler));
        for (Method method : manager.getDeclaredMethods()) {
            if (!method.equals(scheduler))
                assertFalse("must preserve " + method.getName(),
                        FeedRefreshPolicy.isVerifiedAutoScheduler(method));
        }
    }

    @Test
    public void manualRefreshPaginationAndSuccessCallbacksMustRemainUntouched() throws Exception {
        Class<?> manager = FeedAutoRefreshManager.class;
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(
                manager.getDeclaredMethod("refresh", boolean.class)));
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(
                manager.getDeclaredMethod("fetchFeed", Object.class)));
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(
                manager.getDeclaredMethod("postRefreshSucceed", Object.class)));
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(
                manager.getDeclaredMethod("loadMore")));
    }

    @Test
    public void sameSignatureOnAnotherOwnerMustNotSuppressUserGesture() throws Exception {
        Method lookalike = SameShapeButNotAuto.class.getDeclaredMethod("tryRefresh",
                long.class, int.class, SameShapeButNotAuto.Callback.class,
                SameShapeButNotAuto.Job.class);
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(lookalike));
        assertFalse(FeedRefreshPolicy.isVerifiedAutoScheduler(null));
    }
}
