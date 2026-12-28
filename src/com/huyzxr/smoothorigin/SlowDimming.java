package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.view.Choreographer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * To save power, OriginOS dims the screen a little inside apps and raises it again on the home screen. It spreads each
 * change over ten seconds, one tiny step for every frame, and every step goes through a dozen threads down to the
 * display. This part joins the steps of a tenth of a second: the same change in the same time, still too small to see.
 *
 * <p>Everything here runs on the one thread that moves the brightness.
 */
final class SlowDimming implements Part {
    private static final String ANIMATOR = "com.android.server.display.sensor.nit.animate.RampAnimatorNitImpl";
    private static final String HDR_FRAMES = "com.android.server.display.brightness.utils.VivoFrameCallbackManager";
    private static final double PAUSE_NANOS = 100_000_000;
    /** The largest step OriginOS itself makes in such a change, compared with the brightness. */
    private static final float LARGEST_STEP = 0.002f;
    /** With this message OriginOS checks its animation, 30 ms after the last frame it asked for. */
    private static final int CHECK = 4;
    private static final int CHECK_MS = 30;

    private final Field callback;
    private final Field display;
    private final Field running;
    private final Field lastStep;
    private final Field handler;
    private final Field smooth;
    private final Field fast;
    private final Field rate;
    private final Field config;
    private final Field slowRate;
    private final Field light;
    private final Field step;
    private final Field value;
    private final Field setting;
    private final Method settingDone;
    private final Method adjustmentDone;
    private final Field owner;
    private final Method hdrFrames;
    private final Method hasHdrFrames;
    private final Method frameInterval = Choreographer.class.getMethod("getFrameIntervalNanos");
    private final Method lastFrame = Choreographer.class.getMethod("getLastFrameTimeNanos");
    private final boolean used;

    /** The animators that wait for a later frame, and for how many frames. */
    private final Map<Object, Long> waiting = new IdentityHashMap<>();
    /** The animator whose frame runs right now, and for how many frames its next step may wait. */
    private Object current;
    private long pause;
    private volatile int made;
    private volatile int saved;
    private volatile boolean failed;

    SlowDimming(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        Class<?> animator = Class.forName(ANIMATOR, false, system);
        callback = field(animator, "mFrameCallback");
        display = field(animator.getSuperclass(), "mDisplayId");
        running = field(animator, "mloopRunning");
        lastStep = field(animator, "mLastFrameTimeNanos");
        handler = field(animator, "mRefreshHandler");
        smooth = field(animator, "mForceSmooth");
        fast = field(animator, "mUseLcmSpeed");
        rate = field(animator.getSuperclass(), "mRate");
        config = field(animator.getSuperclass(), "mRampConfig");
        slowRate = field(config.getType(), "pemRate");
        light = field(animator, "mLcmBrightness");
        step = field(light.getType(), "mLcmStep");
        value = field(light.getType(), "mLcmCurrentValue");
        setting = field(animator, "mApparentBrightness");
        settingDone = setting.getType().getMethod("isBrightnessFloatEnd");
        adjustmentDone = setting.getType().getMethod("isAdjEnd");
        Class<?> frame = Class.forName(ANIMATOR + "$2", false, system);
        owner = field(frame, "this$0");
        Class<?> frames = Class.forName(HDR_FRAMES, false, system);
        hdrFrames = frames.getMethod("getInstance");
        hasHdrFrames = frames.getMethod("isFrameCallbackAvailable", int.class);
        // OriginOS decides the same way which of its two animators it creates.
        Class<?> sensors = Class.forName("com.vivo.sensor.implement.SensorConfig", true, system);
        used = (boolean) sensors.getMethod("supportNit").invoke(null)
                && !(boolean) sensors.getMethod("useLcmSmooth").invoke(null);
        if (!used) {
            return;
        }
        Method everyFrame = frame.getDeclaredMethod("doFrame", long.class);
        Method nextFrame = animator.getDeclaredMethod("postFrameCallback");
        Method newTarget = animator.getDeclaredMethod("dynamicAdjustBrightness", float.class, int.class, boolean.class);
        module.hook(nextFrame).intercept(chain -> skipFrames(chain.getThisObject()) ? null : chain.proceed());
        module.hook(everyFrame).intercept(this::takeSkippedSteps);
        module.hook(newTarget).intercept(chain -> {
            Object result = chain.proceed();
            stopSkipping(chain.getThisObject());
            return result;
        });
    }

    @Override
    public State apply() {
        return !used ? State.NOT_NEEDED : failed ? State.UNAVAILABLE : State.ACTIVE;
    }

    @Override
    public String details() {
        return " " + saved + " of " + (saved + made) + " steps saved";
    }

    /** Runs a frame of the animation with the steps of all the frames since the last one. */
    private Object takeSkippedSteps(XposedInterface.Chain chain) throws Throwable {
        Object animator = owner.get(chain.getThisObject());
        Object brightness = light.get(animator);
        float one = step.getFloat(brightness);
        long steps = plan(animator, brightness, one, (long) chain.getArg(0));
        step.setFloat(brightness, one * steps);
        current = animator;
        try {
            return chain.proceed();
        } finally {
            current = null;
            step.setFloat(brightness, one);
            made++;
            saved += (int) steps - 1;
        }
    }

    /** Decides how long the next step may wait, and returns how many steps are due now. */
    private long plan(Object animator, Object brightness, float one, long now) {
        pause = 0;
        try {
            long interval = (long) frameInterval.invoke(Choreographer.getInstance());
            boolean invisible = isInvisible(animator);
            if (invisible) {
                pause = Math.min(Math.round(PAUSE_NANOS / interval),
                        (long) (LARGEST_STEP * value.getFloat(brightness) / one));
            }
            long before = lastStep.getLong(animator);
            Long planned = now == before ? null : waiting.remove(animator);
            if (planned == null) {
                return 1;
            }
            // OriginOS reads the refresh rate from this gap, and the pause was ours.
            lastStep.setLong(animator, now - interval);
            long frames = Math.round((double) (now - before) / interval);
            return invisible ? Math.max(1, Math.min(frames, 2 * planned)) : 1;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            return 1;
        }
    }

    /** False when OriginOS has to ask for the very next frame itself. */
    private boolean skipFrames(Object animator) {
        try {
            if (failed || animator != current || !running.getBoolean(animator) || isLedByHdr(animator)) {
                return false;
            }
            Choreographer choreographer = Choreographer.getInstance();
            Choreographer.FrameCallback animation = (Choreographer.FrameCallback) callback.get(animator);
            // After a new target the next frame is asked for as well. One of the two is enough.
            choreographer.removeFrameCallback(animation);
            // Aims between two frames, so that the two animators of a display wake up together.
            long interval = (long) frameInterval.invoke(choreographer);
            long due = (long) lastFrame.invoke(choreographer) + pause * interval - interval / 2;
            long delay = (due - System.nanoTime()) / 1_000_000;
            if (pause < 2 || delay <= 0) {
                return false;
            }
            Handler check = (Handler) handler.get(animator);
            check.removeMessages(CHECK);
            check.sendEmptyMessageDelayed(CHECK, delay + CHECK_MS);
            waiting.put(animator, pause);
            choreographer.postFrameCallbackDelayed(animation, delay);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            failed = true;
            return false;
        }
    }

    /** During HDR pictures the frames of the animation come from somewhere else. OriginOS asks this for every frame. */
    private boolean isLedByHdr(Object animator) throws ReflectiveOperationException {
        return (boolean) hasHdrFrames.invoke(hdrFrames.invoke(null), display.getInt(animator));
    }

    /** Someone may be looking at the new change, so it starts with the next frame. */
    private void stopSkipping(Object animator) throws ReflectiveOperationException {
        if (waiting.containsKey(animator) && !isInvisible(animator)) {
            Choreographer.FrameCallback animation = (Choreographer.FrameCallback) callback.get(animator);
            Choreographer.getInstance().removeFrameCallback(animation);
            Choreographer.getInstance().postFrameCallback(animation);
        }
    }

    /** True only for the slow change to save power, not for the slider, the light sensor or HDR pictures. */
    private boolean isInvisible(Object animator) throws ReflectiveOperationException {
        Object shown = setting.get(animator);
        return (int) rate.getFloat(animator) == slowRate.getInt(config.get(animator))
                && !smooth.getBoolean(animator) && !fast.getBoolean(animator)
                && (boolean) settingDone.invoke(shown) && (boolean) adjustmentDone.invoke(shown);
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
