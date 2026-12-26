package com.huyzxr.smoothorigin;

import android.graphics.RectF;
import android.os.Parcel;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * Runs inside the launcher of OriginOS 6. Springs, blur and refresh rate stay stock. A finished window only lets go of
 * its layers a little earlier, during the last pixels nobody can see, so the next app does not have to wait for it.
 * One letter names are the launcher's own, shortened by its build.
 */
final class LauncherHooks {
    private static final String TAG = "SmoothOrigin";

    /** From when on a spring counts as finished: position and width in px, height share, corner radius in px, alpha. */
    private record Rest(float position, float height, float radius, float alpha) {
        static final Rest NORMAL = new Rest(1.5f, 0, 0, 0);
        static final Rest RAPID = new Rest(2.2f, 0.016f, 1.5f, 0.025f);
    }

    private interface Install {
        void run() throws ReflectiveOperationException;
    }

    private final XposedModule module;
    private final ClassLoader loader;
    private final TransitionClock clock = new TransitionClock();

    LauncherHooks(XposedModule module, ClassLoader loader) {
        this.module = module;
        this.loader = loader;
    }

    void install() {
        // Each part stands alone: a launcher update that renames one class leaves the others working.
        attempt("window animation", this::releaseWindowsEarlier);
        attempt("gesture animation", this::releaseGesturesEarlier);
        attempt("empty blur", this::skipEmptyBlur);
        attempt("frame wait", this::finishGesturesSooner);
    }

    /** The animation that SurfaceFlinger plays by itself. Its limits are entries 12 to 17 of the spring values. */
    private void releaseWindowsEarlier() throws ReflectiveOperationException {
        Class<?> config = type("apptransition.c");
        Field opening = field(config, "c");
        Field start = field(config, "d");
        Field target = field(config, "e");
        Field springs = field(config, "r");

        Constructor<?>[] users = {
                type("apptransition.sfanim.WindowTransition").getDeclaredConstructor(int.class, config),
                type("apptransition.sfanim.LauncherAppTransition2")
                        .getDeclaredConstructor(int.class, type("apptransition.a"), config),
                type("n.l").getDeclaredConstructor(config)};
        for (Constructor<?> user : users) {
            int position = user.getParameterCount() - 1;
            hook(user, chain -> {
                Object values = chain.getArg(position);
                boolean rapid = clock.isRapid(SystemClock.uptimeMillis());
                float[] stock = values == null ? null : (float[]) springs.get(values);
                if (stock == null || stock.length < 18) {
                    return chain.proceed();
                }
                if (!rapid && isOpening((RectF) start.get(values), (RectF) target.get(values),
                        opening.getBoolean(values))) {
                    return chain.proceed();
                }
                // The launcher keeps this array for later animations, so only this one gets a changed copy.
                springs.set(values, relaxed(stock, rapid ? Rest.RAPID : Rest.NORMAL));
                try {
                    return chain.proceed();
                } finally {
                    springs.set(values, stock);
                }
            });
        }
    }

    private static boolean isOpening(RectF start, RectF target, boolean fallback) {
        if (start == null || target == null) {
            return fallback;
        }
        float growth = target.width() * target.height() - start.width() * start.height();
        return Math.abs(growth) > 100 ? growth > 0 : fallback;
    }

    private static float[] relaxed(float[] stock, Rest rest) {
        float[] values = stock.clone();
        float[] limits = {rest.position, rest.position, rest.position, rest.height, rest.alpha, rest.radius};
        for (int i = 0; i < limits.length; i++) {
            values[12 + i] = Math.max(values[12 + i], limits[i]);
        }
        return values;
    }

    /** The animation the launcher plays itself: gestures, recent apps and interrupted transitions. */
    private void releaseGesturesEarlier() throws ReflectiveOperationException {
        Class<?> animation = type("apptransition.utils.RectFSpringAnim");
        Field[] position = {field(animation, "Y"), field(animation, "Z"), field(animation, "a0")};
        Field height = field(animation, "b0");
        Field radius = field(animation, "d0");
        Field alpha = field(animation, "e0");
        hook(animation.getDeclaredMethod("D0"), chain -> {
            Object self = chain.getThisObject();
            Rest rest = clock.isRapid(SystemClock.uptimeMillis()) ? Rest.RAPID : Rest.NORMAL;
            for (Field axis : position) {
                raise(axis, self, rest.position);
            }
            raise(height, self, rest.height);
            raise(radius, self, rest.radius);
            raise(alpha, self, rest.alpha);
            return chain.proceed();
        });
    }

    private static void raise(Field field, Object owner, float least) throws IllegalAccessException {
        if (field.getFloat(owner) < least) {
            field.setFloat(owner, least);
        }
    }

    /** A blur from nothing to nothing shows nothing, but still costs the GPU a pass on every frame. */
    private void skipEmptyBlur() throws ReflectiveOperationException {
        Class<?> transition = type("apptransition.sfanim.WindowTransition");
        Class<?> spring = type("n.p");
        Field blurs = field(transition, "u");
        Field blur = field(transition, "v");
        Field from = field(spring, "b");
        Field to = field(spring, "c");
        hook(transition.getDeclaredMethod("writeToParcel", Parcel.class, int.class), chain -> {
            Object self = chain.getThisObject();
            Object range = blurs.getBoolean(self) ? blur.get(self) : null;
            if (range != null && from.getFloat(range) <= 0.01f && to.getFloat(range) <= 0.01f) {
                blurs.setBoolean(self, false);
            }
            return chain.proceed();
        });
    }

    /** After a swipe to recent apps the launcher waits 3 drawn frames before it lets go of the old window. */
    private void finishGesturesSooner() throws ReflectiveOperationException {
        Method frames = type("com.android.quickstep.utils.DeferFrameUtils")
                .getDeclaredMethod("getDeferFrameCount", String.class, boolean.class);
        hook(frames, chain -> chain.proceed() instanceof Integer count ? Math.min(count, 1) : 1);
    }

    private void hook(Executable target, XposedInterface.Hooker hooker) {
        module.hook(target).intercept(hooker);
    }

    private void attempt(String part, Install install) {
        try {
            install.run();
            module.log(Log.INFO, TAG, "Launcher: " + part + " ready");
        } catch (ReflectiveOperationException | RuntimeException e) {
            module.log(Log.WARN, TAG, "Launcher: " + part + " is not available in this version", e);
        }
    }

    private Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
