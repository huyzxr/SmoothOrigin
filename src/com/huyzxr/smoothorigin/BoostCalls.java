package com.huyzxr.smoothorigin;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * OriginOS asks its boost service for speed many times during every animation. When that service is switched off, each
 * request searches for it again and waits, often while it holds up the window manager. This part makes the requests
 * give up at once, the way they do in apps that may not use the service. The news that a screen pauses or resumes goes
 * to the service another way, which knows no such switch, so it is not sent at all.
 */
final class BoostCalls implements Part {
    private final Field blocked = field("com.vivo.framework.vperf.VPerformance", "sIsUntrustedDomain");
    private final Field supported = field("com.vivo.framework.vperf.VPerfControl", "isSupport");
    private final boolean wasBlocked = blocked.getBoolean(null);
    private final boolean wasSupported = supported.getBoolean(null);
    private volatile boolean off;
    private volatile int skipped;

    BoostCalls(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        keepScreenNews(module, system);
    }

    /** Two searches for every app that opens or closes, 5 ms each, with the window manager locked. */
    private void keepScreenNews(XposedModule module, ClassLoader system) {
        Method paused;
        Method resumed;
        try {
            Class<?> screens = Class.forName("com.android.server.wm.VivoTaskFragmentImpl", false, system);
            paused = screens.getDeclaredMethod("activityPauseTrigger", Intent.class, ActivityInfo.class, ApplicationInfo.class);
            resumed = screens.getDeclaredMethod("activityResumeTrigger",
                    Intent.class, ActivityInfo.class, ApplicationInfo.class, boolean.class);
        } catch (ReflectiveOperationException e) {
            return; // A version that does not tell the service.
        }
        for (Method news : new Method[]{paused, resumed}) {
            module.hook(news).intercept(chain -> {
                if (!off) {
                    return chain.proceed();
                }
                skipped++;
                return null;
            });
        }
    }

    /** Whether there is something to do for the parts that step in while the service is off. */
    static State withoutService() throws ReflectiveOperationException {
        return switch (Sys.serviceState("vivo-vperf-hal-1-0")) {
            case "stopped" -> State.ACTIVE;
            case "running" -> State.RESTING;
            default -> State.NOT_NEEDED;
        };
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        State state = withoutService();
        off = state == State.ACTIVE;
        blocked.setBoolean(null, wasBlocked || off);
        supported.setBoolean(null, wasSupported && !off);
        return state;
    }

    @Override
    public String details() {
        return " " + skipped + " screen changes";
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        off = false;
        blocked.setBoolean(null, wasBlocked);
        supported.setBoolean(null, wasSupported);
    }

    private static Field field(String owner, String name) throws ReflectiveOperationException {
        Field field = Class.forName(owner).getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
