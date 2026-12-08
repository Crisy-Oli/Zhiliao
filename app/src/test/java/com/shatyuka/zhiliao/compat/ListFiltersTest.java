package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/** Deterministic randomized property tests for both feed and comment ad filtering. */
public class ListFiltersTest {
    private static class Advertisement {}
    private static class SponsoredChild extends Advertisement {}
    private static class Organic {
        private final int id;
        Organic(int id) { this.id = id; }
    }

    @Test
    public void noAdsPreservesExactListIdentity() {
        List<Object> data = Arrays.asList(new Organic(1), null, new Organic(2));
        assertSame(data, ListFilters.withoutType(data, Advertisement.class));
        assertSame(Collections.emptyList(),
                ListFilters.withoutType(Collections.emptyList(), Advertisement.class));
        assertNull(ListFilters.withoutType(null, Advertisement.class));
        assertSame(data, ListFilters.withoutType(data, null));
    }

    @Test
    public void subtypeAdsAreRemovedFromImmutableInputWithoutMutatingOriginal() {
        List<Object> data = Collections.unmodifiableList(
                Arrays.asList(new Organic(1), new SponsoredChild(), null, new Advertisement()));
        List<?> clean = ListFilters.withoutType(data, Advertisement.class);
        assertNotSame(data, clean);
        assertEquals(2, clean.size());
        assertTrue(clean.get(0) instanceof Organic);
        assertNull(clean.get(1));
        assertEquals(4, data.size());
        assertTrue(data.get(1) instanceof SponsoredChild);
    }

    @Test
    public void preservesNonAdvertisementIdentityAndOrderForThousandsOfInputs() {
        Random rng = new Random(0xA17E18L);
        for (int trial = 0; trial < 2000; trial++) {
            int count = rng.nextInt(80);
            List<Object> input = new ArrayList<>();
            List<Object> expected = new ArrayList<>();
            boolean hasAd = false;
            for (int i = 0; i < count; i++) {
                int kind = rng.nextInt(5);
                Object value = kind == 0 ? new Advertisement()
                        : kind == 1 ? new SponsoredChild()
                        : kind == 2 ? null : new Organic(i);
                input.add(value);
                if (value instanceof Advertisement)
                    hasAd = true;
                else
                    expected.add(value);
            }
            List<Object> snapshot = new ArrayList<>(input);
            for (List<Object> candidate : Arrays.asList(input, new LinkedList<>(input))) {
                List<Object> view = Collections.unmodifiableList(candidate);
                List<?> output = ListFilters.withoutType(view, Advertisement.class);
                assertEquals(expected, output);
                assertEquals(snapshot, candidate);
                assertEquals(!hasAd, output == view);
                assertSame(output, ListFilters.withoutType(output, Advertisement.class));
            }
        }
    }
    @Test
    public void sequentialListNeverUsesAnIndexedRead() {
        LinkedList<Object> sequential = new LinkedList<Object>() {
            @Override public Object get(int index) {
                throw new AssertionError("indexed traversal is quadratic on sequential lists");
            }
        };
        Object first = new Organic(1);
        Object last = new Organic(2);
        for (int i = 0; i < 4096; i++) sequential.add(first);
        assertSame(sequential, ListFilters.withoutType(sequential, Advertisement.class));
        sequential.add(new SponsoredChild());
        sequential.add(null);
        sequential.add(last);
        List<?> result = ListFilters.withoutType(sequential, Advertisement.class);
        assertEquals(4098, result.size());
        assertSame(first, result.get(4095));
        assertNull(result.get(4096));
        assertSame(last, result.get(4097));
        assertEquals(4099, sequential.size());
    }
}
