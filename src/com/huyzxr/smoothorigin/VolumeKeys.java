package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.stream.Stream;

import io.github.libxposed.api.XposedModule;

/**
 * Android holds back every press of a volume key for 150 ms, in case the power key follows: both together take a
 * screenshot or silence the phone. Only then does the volume change and its bar come up. Keys that are meant together
 * are pressed almost at once, so this part shortens the wait. Android recognizes them for as long as before; when the
 * power key comes late, the volume has just moved by a step already.
 *
 * <p>On the way to the bar the press goes through several threads, and each of them queues for a core when the phone is
 * busy. OriginOS puts the two that draw the bar ahead of others itself, but only once the bar is there. This part makes
 * the same call as soon as the key is down, and includes the threads that come before.
 */
final class VolumeKeys implements Part {
    private static final long ANDROID_WAIT_MS = 150;
    /** Volume down and power take a screenshot, which should show neither the bar nor a changed volume. */
    private static final long SCREENSHOT_WAIT_MS = 50;

    // Exactly what OriginOS uses for the bar: real-time on the big cores for the main and the drawing thread.
    private static final int DRAWS_NOW = 7;
    // The same for single threads. Of the two kinds with eight places each, OriginOS hardly uses this one.
    private static final int ON_ALL_CORES = 5;
    private static final int LEVEL = 2;
    private static final int OPTION = 2;
    /** Long enough for the bar to come up on a phone that is busy starting apps. */
    private static final int DURATION_MS = 1200;
    /** A key that is held down asks again before the time is over. */
    private static final long AGAIN_MS = 600;

    private static final String BAR = "com.android.systemui";
    /** Tells the bar about a new volume. Linux keeps 15 letters of a name. */
    private static final String NEWS = "VolumeDialogCon";
    private static final String SOUND = "AudioService";

    /** Threads a press goes through in one process. */
    private record Way(int pid, int[] threads) {
        private static final Way UNKNOWN = new Way(0, new int[0]);
    }

    private final Method drawNow;
    private final Method setRealTime;
    private final HandlerThread thread = new HandlerThread("SmoothOrigin keys", Process.THREAD_PRIORITY_URGENT_AUDIO);
    private final Handler handler;
    private final Runnable request = this::prefer;

    private volatile Way inSystem = Way.UNKNOWN;
    private volatile Way inBar = Way.UNKNOWN;
    private volatile long lastRequest = -AGAIN_MS;
    private volatile int requests;
    private volatile int refused;

    VolumeKeys(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        drawNow = method(system, "com.vivo.services.vboost.function.lists.ProcessPriorityFunction",
                "realSetProcessPriority", int.class, int.class, int.class, boolean.class);
        setRealTime = method(system, "com.vivo.services.qos.util.RTUtils", "setThreadRT",
                boolean.class, int.class, int.class, int.class, int.class, int.class, int[].class);
        Method holdBackUntil = method(system, "com.android.server.policy.KeyCombinationManager",
                "getKeyInterceptTimeout", int.class);
        thread.start();
        handler = new Handler(thread.getLooper());
        module.hook(holdBackUntil).intercept(chain -> {
            long until = (long) chain.proceed();
            int key = (int) chain.getArg(0);
            boolean isVolume = key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN;
            // Without a time the key is up again, or the screen was off.
            return until > 0 && isVolume ? shorten(key, until) : until;
        });
    }

    @Override
    public State apply() {
        findThreads();
        return State.ACTIVE;
    }

    @Override
    public void undo() {
        thread.quit();
    }

    @Override
    public String details() {
        return " " + requests + " requests, " + refused + " refused, "
                + (inSystem.threads.length + inBar.threads.length) + " threads";
    }

    /** Runs on the thread that hands out every touch as well, so the priority is asked for elsewhere. */
    private long shorten(int key, long until) {
        long now = SystemClock.uptimeMillis();
        if (now - lastRequest >= AGAIN_MS) {
            lastRequest = now;
            handler.post(request);
        }
        return until - ANDROID_WAIT_MS + (key == KeyEvent.KEYCODE_VOLUME_DOWN ? SCREENSHOT_WAIT_MS : 0);
    }

    private void prefer() {
        // An error here must never take the system down with it.
        try {
            if (!askForAll()) {
                // SystemUI has started again since the last check.
                findThreads();
                if (!askForAll()) {
                    refused++;
                    return;
                }
            }
            requests++;
        } catch (Throwable t) {
            refused++;
        }
    }

    private boolean askForAll() throws ReflectiveOperationException {
        boolean drawing = (int) drawNow.invoke(null, DURATION_MS, inBar.pid, DRAWS_NOW, true) == 0;
        return ask(inSystem) & ask(inBar) & drawing;
    }

    private boolean ask(Way way) throws ReflectiveOperationException {
        return way.threads.length > 0
                && (boolean) setRealTime.invoke(null, true, ON_ALL_CORES, LEVEL, OPTION, DURATION_MS, way.pid, way.threads);
    }

    private synchronized void findThreads() {
        if (inSystem.threads.length == 0) {
            int system = Process.myPid();
            inSystem = way(system, system, Sys.threadsByName(system).get(SOUND));
        }
        int bar = Sys.find(inBar.pid, BAR::equals);
        if (bar != inBar.pid || inBar.threads.length == 0) {
            inBar = way(bar, Sys.threadsByName(bar).get(NEWS));
        }
    }

    /** Leaves out threads that are not there, and those the kernel would move to the small cores for their new priority. */
    private static Way way(int pid, Integer... threads) {
        return new Way(pid, Stream.of(threads).filter(Objects::nonNull).mapToInt(Integer::intValue)
                .filter(RealTimeCores::set).toArray());
    }

    private static Method method(ClassLoader system, String owner, String name, Class<?>... types)
            throws ReflectiveOperationException {
        Method method = Class.forName(owner, false, system).getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }
}
