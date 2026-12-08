package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.*;

/**
 * Regression for home-feed "cannot pull/load" incidents:
 * never synthesize an empty data page from a nonempty server page.
 */
public class FeedBatchFilterTest {
    private static class Ad {}
    private static class Organic { final int id; Organic(int id) {this.id = id;} }

    @Test
    public void allAdPageRetainsOriginalIdentityToAvoidFalseEndOfFeed() {
        List<Object> incoming = Collections.unmodifiableList(
                Arrays.asList(new Ad(), new Ad()));
        assertSame(incoming, FeedBatchFilter.withoutAdsSafely(incoming, Ad.class));
        assertEquals(2, incoming.size());
    }

    @Test
    public void mixedPageRemovesOnlyAdsWithoutMutatingHostList() {
        Organic one = new Organic(1);
        Organic two = new Organic(2);
        List<Object> incoming = Collections.unmodifiableList(
                Arrays.asList(new Ad(), one, new Ad(), two));
        List<?> result = FeedBatchFilter.withoutAdsSafely(incoming, Ad.class);
        assertEquals(2, result.size());
        assertSame(one, result.get(0));
        assertSame(two, result.get(1));
        assertEquals(4, incoming.size());
    }

    @Test
    public void emptyAndNullPagesArePreservedExactly() {
        List<Object> empty = Collections.emptyList();
        assertSame(empty, FeedBatchFilter.withoutAdsSafely(empty, Ad.class));
        assertNull(FeedBatchFilter.withoutAdsSafely(null, Ad.class));
    }

    @Test
    public void randomizedPagesNeverLoseTheirOnlyAvailableItems() {
        Random rng = new Random(0x41812);
        for (int trial = 0; trial < 5000; trial++) {
            int count = rng.nextInt(100);
            List<Object> page = new ArrayList<>();
            List<Object> organic = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Object item = rng.nextBoolean() ? new Ad() : new Organic(i);
                page.add(item);
                if (!(item instanceof Ad))
                    organic.add(item);
            }
            List<?> filtered = FeedBatchFilter.withoutAdsSafely(
                    Collections.unmodifiableList(page), Ad.class);
            if (page.isEmpty() || organic.isEmpty()) {
                assertEquals(page, filtered);
                if (!page.isEmpty())
                    assertFalse(filtered.isEmpty());
            } else {
                assertEquals(organic, filtered);
            }
            assertEquals(count, page.size());
        }
    }
}
