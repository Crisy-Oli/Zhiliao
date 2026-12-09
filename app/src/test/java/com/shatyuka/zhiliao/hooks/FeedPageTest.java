package com.shatyuka.zhiliao.hooks;

import org.junit.Test;

import java.util.*;
import static org.junit.Assert.*;

public class FeedPageTest {
    private static class Ad {}
    private static final class Subclass extends Ad {}

    @Test public void preservesPagingAndOrganicIdentityForAllShortPages() {
        Object[] kinds = {new Ad(), new Subclass(), new Object(), null};
        for (int n = 0, combinations = 1; n <= 7; n++, combinations *= kinds.length) {
            for (int code = 0; code < combinations; code++) {
                List<Object> input = new LinkedList<>();
                List<Object> expected = new ArrayList<>();
                int digit = code;
                for (int i = 0; i < n; i++, digit /= kinds.length) {
                    Object entry = kinds[digit % kinds.length];
                    input.add(entry);
                    if (entry != kinds[0]) expected.add(entry);
                }
                List<Object> snapshot = new ArrayList<>(input);
                List<?> readOnly = Collections.unmodifiableList(input);
                List<?> result = FeedPage.filter(readOnly, Ad.class);
                if (expected.isEmpty() || expected.size() == input.size())
                    assertSame(readOnly, result);
                else
                    assertEquals(expected, result);
                assertEquals(snapshot, input);
                assertSame(result, FeedPage.filter(result, Ad.class));
            }
        }
        assertNull(FeedPage.filter(null, Ad.class));
    }

    @Test public void sequentialInputDoesNotUseIndexedTraversal() {
        List<Object> input = new LinkedList<Object>() {
            @Override public Object get(int i) { throw new AssertionError("indexed read"); }
        };
        input.add(new Ad());
        Object organic = new Object();
        input.add(organic);
        assertSame(organic, FeedPage.filter(input, Ad.class).get(0));
    }
}
