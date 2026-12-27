package com.huyzxr.smoothorigin;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The cores faster than the slowest group, for example 3 to 7, and the call OriginOS has to keep a thread on them. */
final class BigCores {
    /** With only two faster cores, as on a Snapdragon 8 Elite, all these threads would be in each other's way. */
    private static final int ENOUGH = 4;

    private final int[] big;
    private final Method setAffinity;

    BigCores(ClassLoader system) throws ReflectiveOperationException {
        setAffinity = Class.forName("com.vivo.services.qos.util.JniUtils", true, system)
                .getDeclaredMethod("setThreadAffinity", int.class, int[].class);
        setAffinity.setAccessible(true);
        List<Integer> speed = new ArrayList<>();
        for (int cpu = 0; new File("/sys/devices/system/cpu/cpu" + cpu).exists(); cpu++) {
            speed.add(Integer.parseInt(Sys.read("/sys/devices/system/cpu/cpu" + cpu + "/cpu_capacity").trim()));
        }
        int slowest = Collections.min(speed);
        boolean mixed = Collections.max(speed) > slowest;
        List<Integer> faster = new ArrayList<>();
        for (int cpu = 0; cpu < speed.size(); cpu++) {
            if (!mixed || speed.get(cpu) > slowest) {
                faster.add(cpu);
            }
        }
        big = faster.stream().mapToInt(Integer::intValue).toArray();
    }

    boolean areEnough() {
        return big.length >= ENOUGH;
    }

    /**
     * False when the system refuses, for example because the thread is gone. The kernel takes 0 for the calling thread,
     * so an unknown thread must not get through.
     */
    boolean keep(int tid) throws ReflectiveOperationException {
        return tid > 0 && Integer.valueOf(0).equals(setAffinity.invoke(null, tid, big));
    }
}
