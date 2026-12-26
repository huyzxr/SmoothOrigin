package com.huyzxr.smoothorigin;

import android.view.Choreographer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * After a change between the home screen and an app, OriginOS adjusts the brightness in steps too small to see, for ten
 * seconds. It wakes the whole display chain for every frame, although most frames only count down to the next step. This
 * part sleeps until that step, which then comes a frame or two later than before.
 */
final class SlowDimming implements Part {
    private static final String BRIGHTNESS = "com.vivo.sensor.brightness.";
    private static final int RUNNING = -1;

    private final Field controller;
    private final Field state;
    private final Field dimming;
    private final Field framesLeft;
    private final Field smoothing;
    private final Field smoothingDone;
    private final Method frameInterval = Choreographer.class.getMethod("getFrameIntervalNanos");
    private int skipped;

    SlowDimming(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        Class<?> owner = Class.forName(BRIGHTNESS + "dimming.InvisibleDimmingController", false, system);
        Class<?> steps = Class.forName(BRIGHTNESS + "modules.PemBrightness", false, system);
        Class<?> panel = Class.forName(BRIGHTNESS + "dimming.PanelDimmingSimulator", false, system);
        controller = field(owner, "mInstance");
        state = field(owner, "mEmptyFlag");
        dimming = field(steps, "mInstance");
        framesLeft = field(steps, "mCurInterval");
        smoothing = field(panel, "mInstance");
        smoothingDone = field(panel, "mIsDimmingFinish");
        Method everyFrame = Class.forName(owner.getName() + "$1", false, system).getDeclaredMethod("doFrame", long.class);
        module.hook(everyFrame).intercept(chain ->
                sleepUntilNextStep((Choreographer.FrameCallback) chain.getThisObject()) ? null : chain.proceed());
    }

    @Override
    public State apply() {
        return State.ACTIVE;
    }

    @Override
    public String details() {
        return " " + skipped + " frames skipped";
    }

    /** False when this frame has work to do. */
    private boolean sleepUntilNextStep(Choreographer.FrameCallback callback) throws ReflectiveOperationException {
        Object steps = dimming.get(null);
        Object panel = smoothing.get(null);
        int frames = steps == null ? 0 : framesLeft.getInt(steps);
        if (frames <= 0 || state.getInt(controller.get(null)) != RUNNING
                || panel != null && !smoothingDone.getBoolean(panel)) {
            return false;
        }
        Choreographer choreographer = Choreographer.getInstance();
        long frame = (long) frameInterval.invoke(choreographer);
        framesLeft.setInt(steps, 0);
        // The callback runs with the first frame after the delay, so the delay is one frame shorter.
        choreographer.postFrameCallbackDelayed(callback, (frames - 1) * frame / 1_000_000);
        skipped += frames;
        return true;
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
