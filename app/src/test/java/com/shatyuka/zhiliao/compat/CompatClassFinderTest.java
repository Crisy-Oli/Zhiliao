package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

/**
 * Property and regression tests for compatibility lookup, including the
 * off-by-one boundary that broke the entire module in Zhihu 11.18.0.
 */
public class CompatClassFinderTest {
    @Test
    public void namesAreUniqueWithinBoundedSearchSpace() {
        Set<String> letters = new HashSet<>();
        Set<String> numbered = new HashSet<>();
        for (int i = 0; i < 4096; i++) {
            assertTrue("duplicate alphabetic candidate: " + i,
                    letters.add(CompatClassFinder.letters(i)));
            assertTrue("duplicate numbered candidate: " + i,
                    numbered.add(CompatClassFinder.numbered(i)));
        }
    }

    @Test
    public void knownVersionBoundariesAreStable() {
        assertEquals("a", CompatClassFinder.letters(0));
        assertEquals("z", CompatClassFinder.letters(25));
        assertEquals("aa", CompatClassFinder.letters(26));
        assertEquals("ad", CompatClassFinder.letters(29)); // Zhihu 11.16 wrapper
        assertEquals("a0", CompatClassFinder.numbered(26));
        assertEquals("z0", CompatClassFinder.numbered(51));
        assertEquals("a1", CompatClassFinder.numbered(52));
        assertEquals("b1", CompatClassFinder.numbered(53)); // Zhihu 11.18 wrapper
    }

    @Test
    public void regressionB1IsNotInFirst52CandidatesButIsFoundAfterExpansion() {
        ClassLoader loader = getClass().getClassLoader();
        String prefix = "com.shatyuka.zhiliao.compat.";
        assertNull(CompatClassFinder.find(loader, prefix,
                null, 52, klass -> klass == b1.class));
        assertSame(b1.class, CompatClassFinder.find(loader, prefix,
                null, 54, klass -> klass == b1.class));
    }

    @Test
    public void knownClassFastPathRequiresStructuralMatch() {
        ClassLoader loader = getClass().getClassLoader();
        String base = "com.shatyuka.zhiliao.compat.";
        assertSame(b1.class, CompatClassFinder.find(loader, base,
                new String[]{base + "ad", base + "b1"}, 0,
                klass -> klass == b1.class));
        assertNull(CompatClassFinder.find(loader, base,
                new String[]{base + "ad", base + "b1"}, 0,
                klass -> klass == String.class));
    }

    @Test
    public void knownVersionFastPathHasBoundedClassLoaderProbes() {
        class CountingLoader extends ClassLoader {
            int probes;
            CountingLoader(ClassLoader parent) { super(parent); }
            @Override
            public Class<?> loadClass(String name) throws ClassNotFoundException {
                probes++;
                return super.loadClass(name);
            }
        }
        String prefix = "com.shatyuka.zhiliao.compat.";
        CountingLoader loader = new CountingLoader(getClass().getClassLoader());
        Class<?> result = CompatClassFinder.find(loader, prefix,
                new String[]{prefix + "b1", prefix + "ad"}, 260,
                clazz -> clazz == b1.class);
        assertSame(b1.class, result);
        assertEquals("Known symbols should skip the expensive fallback scan", 1, loader.probes);
    }

    @Test
    public void nonexistentSymbolsNeverEscapeAsErrors() {
        assertNull(CompatClassFinder.find(getClass().getClassLoader(),
                "com.shatyuka.never_exists_", null, 64,
                klass -> true));
    }

    @Test
    public void lookupBudgetAndNameIndicesRejectInvalidInputs() {
        try {
            CompatClassFinder.numbered(-1);
            fail("negative indices should be rejected");
        } catch (IllegalArgumentException expected) {
        }
        try {
            CompatClassFinder.find(getClass().getClassLoader(), "x", null,
                    4097, klass -> true);
            fail("unbounded scan should be rejected");
        } catch (IllegalArgumentException expected) {
        }
    }
}

// Deliberately use actual obfuscated-style names as ClassLoader fixtures.
class ad {}
class b1 {}
