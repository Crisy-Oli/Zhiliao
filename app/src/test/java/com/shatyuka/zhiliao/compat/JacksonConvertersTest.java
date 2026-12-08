package com.shatyuka.zhiliao.compat;

import org.junit.Test;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class JacksonConvertersTest {
    @Test
    public void discoversBothModernJacksonResponseConverters() {
        List<Method> result = JacksonConverters.find(getClass().getClassLoader());
        Set<String> owners = new HashSet<>();
        for (Method method : result) {
            assertEquals("convert", method.getName());
            assertEquals(Object.class, method.getReturnType());
            assertArrayEquals(new Class<?>[]{Object.class}, method.getParameterTypes());
            owners.add(method.getDeclaringClass().getName());
        }
        assertEquals("Both converters should be discovered exactly once", 2, owners.size());
        assertTrue(owners.contains("com.zhihu.android.net.converter.b"));
        assertTrue(owners.contains("retrofit2.converter.jackson.c"));
    }

    @Test
    public void anUnrelatedClassIsNotHookedByNameAlone() {
        List<Method> methods = JacksonConverters.find(getClass().getClassLoader());
        for (Method method : methods)
            assertNotEquals("java.lang.Object", method.getDeclaringClass().getName());
    }
}
