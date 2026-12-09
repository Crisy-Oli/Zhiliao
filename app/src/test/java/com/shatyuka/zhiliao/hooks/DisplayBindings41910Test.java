package com.shatyuka.zhiliao.hooks;

import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayBindings41910Test {
    public static class Policy { public boolean isShowLaunchAd(){return true;} }
    public static class PolicyInherited extends Policy {}
    public static class PolicyStatic { public static boolean isShowLaunchAd(){return true;} }
    public static class PolicyBoxed { public Boolean isShowLaunchAd(){return true;} }
    public static class PolicyOverload { public boolean isShowLaunchAd(int unused){return true;} }

    @Test public void launchPolicyRequiresExactInstanceBoolean() throws Exception {
        assertEquals(Policy.class, LaunchAd.resolve41910Policy(Policy.class).getDeclaringClass());
        for (Class<?> wrong : new Class<?>[]{PolicyInherited.class,PolicyStatic.class,
                PolicyBoxed.class,PolicyOverload.class}) {
            assertThrows(NoSuchMethodException.class, () -> LaunchAd.resolve41910Policy(wrong));
        }
    }

    static class ViewFixture {}
    static class Entity {}
    static class Animation extends ViewFixture {}
    static class Frame extends ViewFixture {}

    static class Pager {
        private final Animation mNextAnimationView = new Animation();
        private void setupNextAnswerBtn() {}
    }
    static class ShortFragment {
        private final Frame q = new Frame();
        private final Frame z = new Frame();
        private void initView(ViewFixture v) {}
        private void oj(Entity e) {}
        private void unrelated(ViewFixture v) {}
    }
    static class LegacyFieldOnly {
        private final Frame z = new Frame();
        private void initView(ViewFixture v) {}
        private void oj(Entity e) {}
    }
    static class WrongFieldType {
        private final Animation q = new Animation();
        private void initView(ViewFixture v) {}
        private void oj(Entity e) {}
    }

    private static NextAnswer41910Binding resolve(Class<?> fragment) throws Exception {
        return NextAnswer41910Binding.resolve(Pager.class, fragment, ViewFixture.class,
                Entity.class, Animation.class, Frame.class);
    }

    @Test public void nextButtonUsesNamedLayoutWithoutChangingReferences() throws Exception {
        ShortFragment shortFragment = new ShortFragment();
        NextAnswer41910Binding binding = resolve(ShortFragment.class);
        assertSame(shortFragment.q, binding.shortButton.get(shortFragment));
        assertNotSame(shortFragment.z, binding.shortButton.get(shortFragment));
        Pager pager=new Pager();
        assertSame(pager.mNextAnimationView, binding.pagerButton.get(pager));
        assertEquals("oj",binding.shortSetup.getName());
        for (Class<?> wrong : new Class<?>[]{LegacyFieldOnly.class,WrongFieldType.class}) {
            assertThrows(NoSuchFieldException.class, () -> resolve(wrong));
        }
    }
}
