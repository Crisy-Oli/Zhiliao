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

    @Test public void iteratorWorkIsBoundedByInputPlusOrganicPrefix() {
        Object ad = new Ad();
        for (int n : new int[]{0, 1, 2, 12, 30, 100, 1024}) {
            for (int first = 0; first <= n; first++) {
                final int count = n, firstAd = first;
                int[] reads = {0}, iterators = {0};
                List<Object> input = new AbstractSequentialList<Object>() {
                    @Override public int size() { return count; }
                    @Override public Iterator<Object> iterator() {
                        iterators[0]++;
                        return new Iterator<Object>() {
                            private int position;
                            @Override public boolean hasNext() { return position < count; }
                            @Override public Object next() {
                                if (!hasNext()) throw new NoSuchElementException();
                                reads[0]++;
                                return position++ >= firstAd ? ad : Subclass.class;
                            }
                        };
                    }
                    @Override public ListIterator<Object> listIterator(int i) {
                        throw new AssertionError("indexed traversal");
                    }
                };
                List<?> result = FeedPage.filter(input, Ad.class);
                int readsExpected = n + ((first < n) ? first : 0);
                assertEquals(readsExpected, reads[0]);
                assertEquals(first == 0 || first == n ? (n == 0 ? 0 : 1) : 2, iterators[0]);
                if (first == 0 || first == n) assertSame(input, result);
                else assertEquals(first, result.size());
            }
        }
    }

    @Test public void unknownAdTypeIsNoOpEvenOnAnUnusableIterator() {
        List<?> input = new AbstractList<Object>() {
            @Override public int size() { throw new AssertionError("size"); }
            @Override public Object get(int i) { throw new AssertionError("read"); }
        };
        assertSame(input, FeedPage.filter(input, null));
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
