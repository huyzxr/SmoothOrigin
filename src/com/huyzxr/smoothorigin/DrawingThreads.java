package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * Two threads of an app make its frames. While there is little to draw, the scheduler leaves them on the small cores,
 * where a frame takes longer, although the big cores are idle. This part keeps both threads on the big cores, for the
 * app in front and for the keyboard. The kernel drops the setting whenever a process changes its group, so nothing is
 * left behind when an app leaves the front. The status bar is not included: its single updates, seconds apart, were no
 * faster there, because the big cores have to wake up first.
 *
 * <p>The launcher keeps the setting behind another app as well: it has to answer the swipe that closes that app before
 * the system brings it to the front, and on a small core this first answer took 17 ms instead of 7.
 */
final class DrawingThreads implements Part {
    private static final String GROUPS = "com.vivo.services.qos.policy.list.cgroup.";
    /** An app without a drawing thread is still starting. Until it has one, it needs all cores. */
    private static final int STARTING_MS = 3000;
    private static final int TRIES = 5;

    private final BigCores cores;
    private final Field pid;
    private final Field name;
    private final Field record;
    private final Method drawingThread;
    private final Handler later = new Handler(Looper.myLooper());
    private volatile int moved;
    private volatile boolean refused;

    DrawingThreads(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        cores = new BigCores(system);
        Class<?> process = Class.forName("com.vivo.services.rms.appmng.ProcessInfo", false, system);
        pid = process.getField("mPid");
        name = process.getField("mProcName");
        record = process.getField("mParent");
        drawingThread = record.getType().getDeclaredMethod("getRenderThreadTid");
        drawingThread.setAccessible(true);
        int front = Class.forName(GROUPS + "CGroupConstants", false, system).getField("TOP_APP").getInt(null);
        Method setGroup = Class.forName(GROUPS + "CGroupPolicy", false, system)
                .getDeclaredMethod("setProcessGroupWithFlags", process, int.class);
        if (cores.areEnough()) {
            module.hook(setGroup).intercept(chain -> {
                Object result = chain.proceed();
                onGroupChanged(chain.getArg(0), (int) chain.getArg(1) == front);
                return result;
            });
        }
    }

    /** Apps are handled when they change their group, so there is nothing to do every minute. */
    @Override
    public State apply() {
        if (!cores.areEnough()) {
            return State.NOT_NEEDED;
        }
        return refused && moved == 0 ? State.UNAVAILABLE : State.ACTIVE;
    }

    @Override
    public String details() {
        return " " + moved + " times";
    }

    private void onGroupChanged(Object process, boolean inFront) throws ReflectiveOperationException {
        later.removeCallbacksAndMessages(process);
        if (inFront || Config.LAUNCHER.equals(name.get(process))) {
            keepApp(process, TRIES);
        }
    }

    private void keepApp(Object process, int tries) throws ReflectiveOperationException {
        Object owner = record.get(process);
        int drawing = owner == null ? 0 : (int) drawingThread.invoke(owner);
        if (drawing > 0) {
            boolean kept = cores.keep(pid.getInt(process)) & cores.keep(drawing);
            refused = !kept;
            moved += kept ? 1 : 0;
        } else if (tries > 0) {
            later.postAtTime(() -> keepStartedApp(process, tries - 1), process, SystemClock.uptimeMillis() + STARTING_MS);
        }
    }

    private void keepStartedApp(Object process, int tries) {
        try {
            keepApp(process, tries);
        } catch (ReflectiveOperationException e) {
            // This app stays the way the phone has it.
        }
    }
}
