package com.huyzxr.smoothorigin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedModule;

/**
 * Two SurfaceFlinger threads put every frame together. The scheduler likes to leave them on the small cores, where a
 * frame takes longer than a 144 Hz display allows. OriginOS moves them with the same call, but only for split screen.
 */
final class FrameThreads implements Part {
    private static final String PROGRAM = "/system/bin/surfaceflinger";
    private static final String DRAWING_THREAD = "RenderEngine";

    private final BigCores cores;
    private int pid;

    FrameThreads(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        cores = new BigCores(system);
        followSplitScreen(module, system);
    }

    /** When a split screen animation ends, OriginOS spreads the same threads over all cores again. */
    private void followSplitScreen(XposedModule module, ClassLoader system) {
        Method boost;
        try {
            boost = Class.forName("com.vivo.services.qos.policy.list.MultiTaskPerformancePolicy", false, system)
                    .getDeclaredMethod("boostSurfaceflinger", boolean.class, int.class);
        } catch (ReflectiveOperationException e) {
            return; // A version that leaves the threads alone.
        }
        module.hook(boost).intercept(chain -> {
            Object result = chain.proceed();
            if (Boolean.FALSE.equals(chain.getArg(0))) {
                apply();
            }
            return result;
        });
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        if (!cores.areEnough()) {
            return State.NOT_NEEDED;
        }
        List<Integer> threads = threads();
        boolean moved = threads.size() > 1;
        for (int tid : threads) {
            moved &= cores.keep(tid);
        }
        return moved ? State.ACTIVE : State.UNAVAILABLE;
    }

    @Override
    public String details() {
        StringBuilder text = new StringBuilder();
        for (int tid : threads()) {
            for (String line : Sys.read("/proc/" + pid + "/task/" + tid + "/status").split("\n")) {
                if (line.startsWith("Cpus_allowed_list:")) {
                    text.append(' ').append(tid).append(" on ").append(line.substring(line.indexOf(':') + 1).trim());
                }
            }
        }
        return text.toString();
    }

    /** The main thread and the drawing thread. */
    private List<Integer> threads() {
        pid = Sys.find(pid, PROGRAM::equals);
        List<Integer> found = new ArrayList<>();
        for (int tid : Sys.threads(pid)) {
            if (tid == pid || DRAWING_THREAD.equals(Sys.threadName(pid, tid))) {
                found.add(tid);
            }
        }
        return found;
    }
}
