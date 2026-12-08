package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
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
            List<?> output = ListFilters.withoutType(
                    Collections.unmodifiableList(input), Advertisement.class);
            assertEquals(expected, output);
            assertEquals(snapshot, input);
            assertEquals(!hasAd, output == input
                    || (!hasAd && output.size() == input.size()));
            if (hasAd)
                assertFalse(output == input);
        }
    }
}
