package com.shatyuka.zhiliao.compat;

import com.shatyuka.zhiliao.hooks.IHook;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic, per-feature failure isolation.
 *
 * A broken adapter must never skip a later, unrelated adapter. This contract
 * is intentionally independent of Android so that it can be property tested.
 */
public final class HookBatch {
    private HookBatch() {}

    public interface FailureSink {
        void failed(IHook hook, String phase, Throwable error);
    }

    public static final class Report {
        public final int attempts;
        public final int completedWithoutException;
        public final List<String> failedFeatures;

        private Report(int attempts, int completed, List<String> failedFeatures) {
            this.attempts = attempts;
            this.completedWithoutException = completed;
            this.failedFeatures = Collections.unmodifiableList(
                    new ArrayList<>(failedFeatures));
        }
    }

    public static Report run(IHook[] hooks, ClassLoader loader, FailureSink errors) {
        if (hooks == null || errors == null)
            throw new IllegalArgumentException("hooks and errors are mandatory");
        int completed = 0;
        List<String> failures = new ArrayList<>();
        for (IHook hook : hooks) {
            if (hook == null) {
                failures.add("<null>");
                continue;
            }

            boolean initialized = false;
            try {
                hook.init(loader);
                initialized = true;
            } catch (Throwable error) {
                failures.add(hook.getName());
                errors.failed(hook, "init", error);
            }
            if (!initialized)
                continue;

            try {
                hook.hook();
                completed++;
            } catch (Throwable error) {
                failures.add(hook.getName());
                errors.failed(hook, "hook", error);
            }
        }
        return new Report(hooks.length, completed, failures);
    }
}
