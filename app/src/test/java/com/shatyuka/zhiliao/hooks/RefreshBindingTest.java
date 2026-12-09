package com.shatyuka.zhiliao.hooks;

import com.zhihu.android.app.feed.util.FeedAutoRefreshManager;
import java.lang.reflect.Method;
import org.junit.Test;
import static org.junit.Assert.*;

public class RefreshBindingTest {
    @Test public void onlyOneAuditedMethodCanSuppressRefresh() throws Exception {
        Class<?> owner = FeedAutoRefreshManager.class;
        Method expected = owner.getDeclaredMethod("E", long.class, int.class, gx1.l.class, rb0.m.class);
        Method newBuild = owner.getDeclaredMethod("E", long.class, int.class, sx1.l.class, dc0.m.class);
        assertEquals(expected, RefreshBinding.resolve(41812, owner));
        assertEquals(newBuild, RefreshBinding.resolve(41910, owner));
        assertNotEquals(newBuild, RefreshBinding.resolve(41812, owner));
        assertNotEquals(expected, RefreshBinding.resolve(41910, owner));
        for (int build = 41700; build <= 42000; build++) {
            if (build != 41812 && build != 41910) assertNull(RefreshBinding.resolve(build, owner));
        }
        assertNull(RefreshBinding.resolve(41812, RefreshBindingTest.class));
        assertNull(RefreshBinding.resolve(41812, null));
        for (Method method : owner.getDeclaredMethods()) {
            if (!method.equals(expected)) assertNotEquals(method, RefreshBinding.resolve(41812, owner));
            if (!method.equals(newBuild)) assertNotEquals(method, RefreshBinding.resolve(41910, owner));
        }
    }
}
