package com.huyzxr.smoothorigin;

import android.os.Bundle;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * The launcher draws the open and close animations. OriginOS puts its drawing threads ahead of others itself once an
 * app opens, but leaves the way back to the boost service. With that service off, they queue for a core until the
 * animation is over. This part gives them the same priority with the same call, from the first touch to the last frame.
 */
final class LauncherPriority implements Part {
    // What the launcher reports to the system, and the values that come with it.
    private static final int ICON_TOUCHED = 2003;
    private static final int HOME_GESTURE = 2012;
    private static final int STARTED_FROM_RECENTS = 2013;
    private static final int FINGER_UP = 0;
    private static final int GESTURE_BEGINS = 1;
    private static final int FINGER_LEFT = 2;

    // Exactly what OriginOS uses when an app opens: real-time on the big cores, level 3.
    private static final int ON_BIG_CORES = 6;
    private static final int LEVEL = 3;
    private static final int OPTION = 1;
    private static final int OPENING_MS = 1000;
    /** Closing goes on for up to 1.35 seconds after the finger has left the screen. */
    private static final int CLOSING_MS = 1500;

    private final Method setRealTime;
    private int launcher;
    private int drawingThread;
    private int requests;

    LauncherPriority(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        setRealTime = Class.forName("com.vivo.services.qos.util.RTUtils", false, system).getDeclaredMethod("setThreadRT",
                boolean.class, int.class, int.class, int.class, int.class, int.class, int[].class);
        setRealTime.setAccessible(true);
        Method report = Class.forName("com.vivo.services.qos.event.VBoostEventManager", false, system).getDeclaredMethod(
                "reportEvent", int.class, int.class, String.class, int.class, boolean.class, Bundle.class);
        module.hook(report).intercept(chain -> {
            int duration = duration((int) chain.getArg(3), (boolean) chain.getArg(4), (Bundle) chain.getArg(5));
            if (duration > 0 && Config.LAUNCHER.equals(chain.getArg(2)) && BoostCalls.isServiceOff()) {
                prefer((int) chain.getArg(1), duration);
            }
            return chain.proceed();
        });
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        return BoostCalls.isServiceOff() ? State.ACTIVE : State.NOT_NEEDED;
    }

    @Override
    public String details() {
        return " " + requests + " requests";
    }

    /** How long the animation behind an event needs the priority, or 0 when the event does not start one. */
    private static int duration(int event, boolean begin, Bundle values) {
        if (values == null || !begin) {
            return 0;
        }
        return switch (event) {
            case ICON_TOUCHED -> values.getInt("type", -1) <= FINGER_UP ? OPENING_MS : 0;
            case STARTED_FROM_RECENTS -> OPENING_MS;
            case HOME_GESTURE -> switch (values.getInt("routeId", -1)) {
                case GESTURE_BEGINS -> OPENING_MS;
                case FINGER_LEFT -> CLOSING_MS;
                default -> 0;
            };
            default -> 0;
        };
    }

    private synchronized void prefer(int pid, int duration) throws ReflectiveOperationException {
        if (pid != launcher) {
            launcher = pid;
            drawingThread = 0;
        }
        if (drawingThread == 0) {
            for (int tid : Sys.threads(pid)) {
                if ("RenderThread".equals(Sys.threadName(pid, tid))) {
                    drawingThread = tid;
                }
            }
        }
        int[] threads = drawingThread == 0 ? new int[]{pid} : new int[]{pid, drawingThread};
        if (Boolean.TRUE.equals(setRealTime.invoke(null, true, ON_BIG_CORES, LEVEL, OPTION, duration, pid, threads))) {
            requests++;
        }
    }
}
