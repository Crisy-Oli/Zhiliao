package com.shatyuka.zhiliao.hooks;

import org.junit.Test;
import static org.junit.Assert.*;

public class SearchPresetBindingTest {
    static class Input {}
    static class Output {}
    static class Exact {
        private Output c(Input input) { return null; }
        private Output c(Object other) { return null; }
    }
    static class UnrelatedName { private Output d(Input input) { return null; } }
    static class GenericInput { private Output c(Object input) { return null; } }
    static class GenericOutput { private Object c(Input input) { return null; } }
    static class Static { private static Output c(Input input) { return null; } }

    @Test public void rejectsGenericAlternateAndStaticMappers() throws Exception {
        assertEquals(Input.class, SearchAd.resolvePresetMapper(Exact.class, Input.class,
                Output.class).getParameterTypes()[0]);
        for (Class<?> invalid : new Class<?>[]{UnrelatedName.class, GenericInput.class,
                GenericOutput.class, Static.class}) {
            assertThrows(NoSuchMethodException.class,
                    () -> SearchAd.resolvePresetMapper(invalid, Input.class, Output.class));
        }
    }
}
