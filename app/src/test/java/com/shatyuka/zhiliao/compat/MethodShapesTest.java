package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.*;

public class MethodShapesTest {
    public static class Candidate {
        public boolean flag(String text) { return true; }
        public void reset(String text) {}
        public int count(int value) { return value; }
        public String read() { return "id"; }
    }
    public static class Ambiguous {
        public void a(String text) {}
        public void b(String text) {}
    }

    @Test
    public void matchesBothArgumentsAndReturnTypes() {
        Method method = MethodShapes.uniqueExact(
                Candidate.class, boolean.class, String.class);
        assertNotNull(method);
        assertEquals("flag", method.getName());
        assertNull(MethodShapes.uniqueExact(Candidate.class, int.class, String.class));
        assertNull(MethodShapes.uniqueExact(Candidate.class, void.class, int.class));
    }

    @Test
    public void ambiguityMustNeverChooseArbitraryOverloads() {
        assertNull(MethodShapes.uniqueExact(
                Ambiguous.class, void.class, String.class));
        assertNull(MethodShapes.uniqueReturning(
                Ambiguous.class, void.class, 1));
    }

    @Test
    public void knownUniqueShapeResolvesWithoutDependingOnMethodName() {
        Method method = MethodShapes.uniqueReturning(
                Candidate.class, String.class, 0);
        assertNotNull(method);
        assertEquals("read", method.getName());
    }

    @Test
    public void invalidInputSafelyReturnsNull() {
        assertNull(MethodShapes.uniqueExact(null, void.class));
        assertNull(MethodShapes.uniqueExact(Candidate.class, null));
        assertNull(MethodShapes.uniqueReturning(null, void.class, 1));
        assertNull(MethodShapes.uniqueReturning(Candidate.class, void.class, -1));
    }
}
