package com.huyzxr.smoothorigin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.libxposed.api.XposedModule;

/**
 * Two SurfaceFlinger threads put every frame together. The scheduler likes to leave them on the small cores, where a
 * frame takes longer than a 144 Hz display allows. OriginOS moves them with the same call, but only for split screen.
 */
final class FrameThreads implements Part {
    private static final String PROGRAM = "/system/bin/surfaceflinger";
    private static final String DRAWING_THREAD = "RenderEngine";

    private final int[] cores = bigCores();
    private final Method setAffinity;
    private int pid;

    FrameThreads(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        setAffinity = Class.forName("com.vivo.services.qos.util.JniUtils", true, system)
                .getDeclaredMethod("setThreadAffinity", int.class, int[].class);
        setAffinity.setAccessible(true);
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
        List<Integer> threads = threads();
        boolean moved = threads.size() > 1;
        for (int tid : threads) {
            moved &= Integer.valueOf(0).equals(setAffinity.invoke(null, tid, cores));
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

    /** The cores faster than the slowest group, for example 3 to 7, or all of them if there is only one group. */
    private static int[] bigCores() {
        List<Integer> speed = new ArrayList<>();
        for (int cpu = 0; new File("/sys/devices/system/cpu/cpu" + cpu).exists(); cpu++) {
            speed.add(Integer.parseInt(Sys.read("/sys/devices/system/cpu/cpu" + cpu + "/cpu_capacity").trim()));
        }
        int slowest = Collections.min(speed);
        boolean mixed = Collections.max(speed) > slowest;
        List<Integer> cores = new ArrayList<>();
        for (int cpu = 0; cpu < speed.size(); cpu++) {
            if (!mixed || speed.get(cpu) > slowest) {
                cores.add(cpu);
            }
        }
        return cores.stream().mapToInt(Integer::intValue).toArray();
    }
}
