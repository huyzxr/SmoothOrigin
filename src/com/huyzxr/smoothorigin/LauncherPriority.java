package com.huyzxr.smoothorigin;

import android.os.Bundle;
import android.os.Process;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.stream.Stream;

import io.github.libxposed.api.XposedModule;

/**
 * The launcher draws the open and close animations. OriginOS puts its drawing threads ahead of others itself once an
 * app opens, but leaves the way back to the boost service. With that service off, they queue for a core until the
 * animation is over. This part gives them the same priority with the same call, from the first touch to the last frame.
 *
 * <p>The drawing threads also have to wait for others, which queue just the same: for two helpers of their own, and for
 * the threads of the system that move the windows and lock the window manager meanwhile. So these get it as well.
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
    /** Each kind has eight places. OriginOS hardly uses this one, so the others do not take a place from its own. */
    private static final int ON_ALL_CORES = 5;
    private static final int OPENING_MS = 1000;
    /** Closing goes on for up to 1.35 seconds after the finger has left the screen. */
    private static final int CLOSING_MS = 1500;

    private static final String DRAWING = "RenderThread";
    private static final String[] HELPERS = {"hwuiTask0", "hwuiTask1"};
    private static final String[] WINDOWS = {"android.ui", "android.anim", "android.display"};

    private final Method setRealTime;
    private int launcher;
    private int[] drawing = {};
    private int[] helpers = {};
    private int[] windows = {};
    private int requests;

    LauncherPriority(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        setRealTime = Class.forName("com.vivo.services.qos.util.RTUtils", false, system).getDeclaredMethod("setThreadRT",
                boolean.class, int.class, int.class, int.class, int.class, int.class, int[].class);
        setRealTime.setAccessible(true);
        Method report = Class.forName("com.vivo.services.qos.event.VBoostEventManager", false, system).getDeclaredMethod(
                "reportEvent", int.class, int.class, String.class, int.class, boolean.class, Bundle.class);
        module.hook(report).intercept(chain -> {
            int duration = duration((int) chain.getArg(3), (boolean) chain.getArg(4), (Bundle) chain.getArg(5));
            if (duration > 0 && Config.LAUNCHER.equals(chain.getArg(2)) && BoostCalls.withoutService() == State.ACTIVE) {
                prefer((int) chain.getArg(1), duration);
            }
            return chain.proceed();
        });
    }

    @Override
    public synchronized State apply() throws ReflectiveOperationException {
        if (windows.length == 0) {
            windows = onBigCores(Sys.threadsByName(Process.myPid()), WINDOWS);
        }
        // A launcher that has just started creates them a little later.
        if (launcher > 0 && helpers.length == 0) {
            helpers = onBigCores(Sys.threadsByName(launcher), HELPERS);
        }
        return BoostCalls.withoutService();
    }

    @Override
    public String details() {
        return " " + requests + " requests, " + helpers.length + " helpers, " + windows.length + " window threads";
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
        if (pid != launcher || drawing.length < 2) {
            Map<String, Integer> threads = Sys.threadsByName(pid);
            Integer thread = threads.get(DRAWING);
            launcher = pid;
            drawing = thread == null ? new int[]{pid} : new int[]{pid, thread};
            helpers = onBigCores(threads, HELPERS);
        }
        requests += setRealTime(ON_BIG_CORES, duration, pid, drawing) ? 1 : 0;
        setRealTime(ON_ALL_CORES, duration, pid, helpers);
        setRealTime(ON_ALL_CORES, duration, Process.myPid(), windows);
    }

    private boolean setRealTime(int kind, int duration, int pid, int[] threads) throws ReflectiveOperationException {
        return threads.length > 0
                && Boolean.TRUE.equals(setRealTime.invoke(null, true, kind, LEVEL, OPTION, duration, pid, threads));
    }

    /** Leaves out threads the kernel would move to the small cores for their new priority. */
    private static int[] onBigCores(Map<String, Integer> threads, String[] names) {
        return Stream.of(names).filter(threads::containsKey).mapToInt(threads::get).filter(RealTimeCores::set).toArray();
    }
}
