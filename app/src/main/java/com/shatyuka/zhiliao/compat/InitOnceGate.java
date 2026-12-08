package com.shatyuka.zhiliao.compat;

import java.util.concurrent.atomic.AtomicBoolean;

/** Exactly one successful admission per JVM process, including concurrent callers. */
public final class InitOnceGate {
    private final AtomicBoolean started = new AtomicBoolean(false);

    public boolean tryEnter() {
        return started.compareAndSet(false, true);
    }
}
