package com.shatyuka.zhiliao.hooks;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Exact 41910 bindings. Hide the view without removing the host's stored reference. */
final class NextAnswer41910Binding {
    final Method pagerSetup, shortInit, shortSetup;
    final Field pagerButton, shortButton;

    private NextAnswer41910Binding(Method pagerSetup, Method shortInit, Method shortSetup,
                                   Field pagerButton, Field shortButton) {
        this.pagerSetup = pagerSetup;
        this.shortInit = shortInit;
        this.shortSetup = shortSetup;
        this.pagerButton = pagerButton;
        this.shortButton = shortButton;
    }

    static NextAnswer41910Binding resolve(Class<?> pager, Class<?> shorts, Class<?> view,
                                           Class<?> entity, Class<?> animation, Class<?> frame)
            throws ReflectiveOperationException {
        return new NextAnswer41910Binding(
                instanceVoid(pager, "setupNextAnswerBtn"), instanceVoid(shorts, "initView", view),
                instanceVoid(shorts, "oj", entity),
                instanceField(pager, "mNextAnimationView", animation),
                instanceField(shorts, "q", frame)); // 41910 layout resource: next_button_layout
    }

    private static Method instanceVoid(Class<?> owner, String name, Class<?>... params)
            throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, params);
        if (method.getReturnType() != void.class || Modifier.isStatic(method.getModifiers())
                || Modifier.isAbstract(method.getModifiers())) throw new NoSuchMethodException(name);
        return method;
    }

    private static Field instanceField(Class<?> owner, String name, Class<?> type)
            throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        if (field.getType() != type || Modifier.isStatic(field.getModifiers()))
            throw new NoSuchFieldException(name);
        field.setAccessible(true);
        return field;
    }
}
