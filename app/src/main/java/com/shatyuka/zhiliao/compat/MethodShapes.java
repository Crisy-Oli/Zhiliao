package com.shatyuka.zhiliao.compat;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Stable, ambiguity-safe method selectors. Never choose an arbitrary
 * obfuscated method just because it appears first in getDeclaredMethods().
 */
public final class MethodShapes {
    private MethodShapes() {}

    public static Method uniqueExact(Class<?> target, Class<?> returnType,
                                     Class<?>... args) {
        if (target == null || returnType == null || args == null)
            return null;
        Method match = null;
        for (Method method : target.getDeclaredMethods()) {
            if (method.getReturnType() == returnType
                    && Arrays.equals(method.getParameterTypes(), args)) {
                if (match != null)
                    return null; // fail closed on ambiguous signatures
                match = method;
            }
        }
        return match;
    }

    public static Method uniqueReturning(Class<?> target, Class<?> returnType,
                                         int argumentCount) {
        if (target == null || returnType == null || argumentCount < 0)
            return null;
        Method match = null;
        for (Method method : target.getDeclaredMethods()) {
            if (method.getReturnType() == returnType
                    && method.getParameterCount() == argumentCount) {
                if (match != null)
                    return null;
                match = method;
            }
        }
        return match;
    }
}
