package com.shatyuka.zhiliao;

/** Resolve the wrapper for a known host build without a broad scan or loading it on other builds. */
final class WebViewBinding {
    private static final int AUDITED_VERSION = 41812;
    private static final String AUDITED_CLASS = "com.zhihu.android.app.mercury.web.b1";

    private WebViewBinding() {}

    static Class<?> resolve(int version, ClassLoader loader, Class<?> baseClass) {
        if (version != AUDITED_VERSION || loader == null || baseClass == null)
            return null;
        try {
            Class<?> wrapper = loader.loadClass(AUDITED_CLASS);
            return wrapper.getSuperclass() == baseClass ? wrapper : null;
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }
}
