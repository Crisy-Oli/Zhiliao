package com.shatyuka.zhiliao;

import com.zhihu.android.app.mercury.web.b1;
import org.junit.Test;

import java.util.ArrayList;

import static org.junit.Assert.*;

public class WebViewBindingTest {
    @Test public void auditedExactTypeAndSuperclassAreRequired() {
        ClassLoader loader = b1.class.getClassLoader();
        assertSame(b1.class, WebViewBinding.resolve(41812, loader, ArrayList.class));
        assertNull(WebViewBinding.resolve(41812, loader, Object.class));
        assertNull(WebViewBinding.resolve(41812, null, ArrayList.class));
        assertNull(WebViewBinding.resolve(41812, loader, null));
    }
    @Test public void unknownHostNeverAttemptsToLoadTheBinding() {
        ClassLoader mustNotLoad = new ClassLoader() {
            @Override public Class<?> loadClass(String className) {
                throw new AssertionError("unknown host attempted to load " + className);
            }
        };
        for (int build = 41600; build <= 42200; build++)
            if (build != 41812)
                assertNull(WebViewBinding.resolve(build, mustNotLoad, ArrayList.class));
    }
    @Test public void missingOrIncompatibleWrapperDoesNotThrow() {
        ClassLoader missing = new ClassLoader() {
            @Override public Class<?> loadClass(String name) throws ClassNotFoundException {
                throw new ClassNotFoundException(name);
            }
        };
        ClassLoader incompatible = new ClassLoader() {
            @Override public Class<?> loadClass(String name) {
                throw new VerifyError(name);
            }
        };
        assertNull(WebViewBinding.resolve(41812, missing, ArrayList.class));
        assertNull(WebViewBinding.resolve(41812, incompatible, ArrayList.class));
    }
}
