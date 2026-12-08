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

    public static final class Timing {
        public final String feature;
        public final long elapsedNanos;
        public final boolean noException;

        private Timing(String feature, long elapsedNanos, boolean noException) {
            this.feature = feature;
            this.elapsedNanos = Math.max(elapsedNanos, 0L);
            this.noException = noException;
        }
    }

    public static final class Report {
        public final long totalElapsedNanos;
        public final List<Timing> timings;
        public final int attempts;
        public final int completedWithoutException;
        public final List<String> failedFeatures;

        private Report(int attempts, int completed, List<String> failedFeatures,
                       List<Timing> timings, long totalElapsedNanos) {
            this.totalElapsedNanos = Math.max(totalElapsedNanos, 0L);
            this.timings = Collections.unmodifiableList(new ArrayList<>(timings));
            this.attempts = attempts;
            this.completedWithoutException = completed;
            this.failedFeatures = Collections.unmodifiableList(
                    new ArrayList<>(failedFeatures));
        }
    }

    private static void safelyReport(FailureSink sink, IHook hook,
                                     String phase, Throwable error) {
        try {
            sink.failed(hook, phase, error);
        } catch (Throwable ignored) {
            // Logging infrastructure must not break unrelated hook registration.
        }
    }

    public static Report run(IHook[] hooks, ClassLoader loader, FailureSink errors) {
        if (hooks == null || errors == null)
            throw new IllegalArgumentException("hooks and errors are mandatory");
        long startedAt = System.nanoTime();
        int completed = 0;
        List<String> failures = new ArrayList<>();
        List<Timing> timings = new ArrayList<>();
        for (IHook hook : hooks) {
            long featureStartedAt = System.nanoTime();
            if (hook == null) {
                failures.add("<null>");
                timings.add(new Timing("<null>", System.nanoTime() - featureStartedAt, false));
                continue;
            }

            boolean initialized = false;
            try {
                hook.init(loader);
                initialized = true;
            } catch (Throwable error) {
                failures.add(hook.getName());
                safelyReport(errors, hook, "init", error);
            }
            if (!initialized) {
                timings.add(new Timing(hook.getName(),
                        System.nanoTime() - featureStartedAt, false));
                continue;
            }

            try {
                hook.hook();
                completed++;
            } catch (Throwable error) {
                failures.add(hook.getName());
                safelyReport(errors, hook, "hook", error);
            }
            timings.add(new Timing(hook.getName(),
                    System.nanoTime() - featureStartedAt,
                    !failures.contains(hook.getName())));
        }
        return new Report(hooks.length, completed, failures,
                timings, System.nanoTime() - startedAt);
    }
}
