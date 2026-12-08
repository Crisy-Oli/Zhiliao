package com.shatyuka.zhiliao.compat;

import com.shatyuka.zhiliao.hooks.IHook;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** Property regression: every adapter runs independently regardless of neighbors. */
public class HookBatchTest {
    private static class Simulated implements IHook {
        final String name;
        final boolean failInit;
        final boolean failHook;
        int initCalls;
        int hookCalls;

        Simulated(int index, boolean failInit, boolean failHook) {
            this.name = "hook-" + index;
            this.failInit = failInit;
            this.failHook = failHook;
        }
        @Override public String getName() { return name; }
        @Override public void init(ClassLoader loader) {
            initCalls++;
            if (failInit)
                throw new IllegalStateException("simulated broken host class");
        }
        @Override public void hook() {
            hookCalls++;
            if (failHook)
                throw new AssertionError("simulated hook verifier error");
        }
    }

    @Test
    public void failuresNeverPreventLaterIndependentHooksFromRunning() {
        List<String> errors = new ArrayList<>();
        IHook[] hooks = {
                new Simulated(0, true, false),
                new Simulated(1, false, true),
                new Simulated(2, false, false)
        };
        HookBatch.Report report = HookBatch.run(hooks, getClass().getClassLoader(),
                (hook, stage, error) -> errors.add(stage + ":" + hook.getName()));

        assertEquals(3, report.attempts);
        assertEquals(1, report.completedWithoutException);
        assertEquals(2, report.failedFeatures.size());
        assertEquals(2, errors.size());
        assertEquals("init:hook-0", errors.get(0));
        assertEquals("hook:hook-1", errors.get(1));
        assertEquals(1, ((Simulated) hooks[2]).hookCalls);
        assertEquals(0, ((Simulated) hooks[0]).hookCalls);
    }

    @Test
    public void randomizedFailurePatternsPreserveOrderAndCounts() {
        Random rand = new Random(0x20261208L);
        for (int trial = 0; trial < 1000; trial++) {
            int size = rand.nextInt(80);
            IHook[] hooks = new IHook[size];
            int expectedComplete = 0, expectedFails = 0;
            for (int i = 0; i < size; i++) {
                boolean initFails = rand.nextInt(6) == 0;
                boolean hookFails = rand.nextInt(7) == 0;
                hooks[i] = new Simulated(i, initFails, hookFails);
                if (!initFails && !hookFails)
                    expectedComplete++;
                else
                    expectedFails++;
            }
            List<String> seen = new ArrayList<>();
            HookBatch.Report report = HookBatch.run(hooks,
                    getClass().getClassLoader(),
                    (hook, stage, error) -> seen.add(hook.getName()));
            assertEquals(size, report.attempts);
            assertEquals(expectedComplete, report.completedWithoutException);
            assertEquals(expectedFails, report.failedFeatures.size());
            assertEquals(expectedFails, seen.size());
            int lastSeenIndex = -1;
            for (int i = 0; i < size; i++) {
                Simulated item = (Simulated) hooks[i];
                assertEquals(1, item.initCalls);
                assertEquals(item.failInit ? 0 : 1, item.hookCalls);
            }
            for (String name : seen) {
                int idx = Integer.parseInt(name.substring(5));
                assertTrue("ordered failures", idx > lastSeenIndex);
                lastSeenIndex = idx;
            }
        }
    }

    @Test
    public void faultyLoggingSinkDoesNotSkipLaterFeatures() {
        Simulated first = new Simulated(0, true, false);
        Simulated second = new Simulated(1, false, false);
        HookBatch.Report report = HookBatch.run(
                new IHook[]{first, second},
                getClass().getClassLoader(),
                (hook, stage, error) -> { throw new IllegalStateException("sink unavailable"); });
        assertEquals(1, report.completedWithoutException);
        assertEquals(1, second.hookCalls);
        assertEquals(2, report.timings.size());
        assertTrue(report.timings.get(0).elapsedNanos >= 0);
        assertFalse(report.timings.get(0).noException);
        assertTrue(report.timings.get(1).noException);
        assertTrue(report.totalElapsedNanos >= 0);
    }

    @Test
    public void failureListCannotBeModifiedByCallers() {
        HookBatch.Report report = HookBatch.run(
                new IHook[]{new Simulated(0, true, false)},
                getClass().getClassLoader(),
                (hook, phase, throwable) -> {});
        try {
            report.failedFeatures.clear();
            fail("report must be immutable");
        } catch (UnsupportedOperationException expected) {
        }
    }
}
