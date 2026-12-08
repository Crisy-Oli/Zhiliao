package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class InitOnceGateTest {
    @Test
    public void everySubsequentCallIsRejected() {
        InitOnceGate gate = new InitOnceGate();
        assertTrue(gate.tryEnter());
        for (int i = 0; i < 10000; i++)
            assertFalse(gate.tryEnter());
    }

    @Test
    public void concurrentCallersAdmitExactlyOneInitialization() throws Exception {
        for (int run = 0; run < 15; run++) {
            InitOnceGate gate = new InitOnceGate();
            int threads = 24;
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(threads);
            AtomicInteger admitted = new AtomicInteger();
            for (int i = 0; i < threads; i++) {
                Thread thread = new Thread(() -> {
                    ready.countDown();
                    try {
                        start.await();
                        if (gate.tryEnter())
                            admitted.incrementAndGet();
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
                thread.start();
            }
            ready.await();
            start.countDown();
            done.await();
            assertEquals(1, admitted.get());
            assertFalse(gate.tryEnter());
        }
    }
}
