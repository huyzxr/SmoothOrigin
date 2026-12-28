package com.huyzxr.smoothorigin;

/**
 * A switch of the OriginOS kernel for a single thread: whenever it runs with real-time priority, it gets one of the big
 * cores. Without the switch the scheduler prefers the small ones for such a thread. At normal priority nothing changes.
 * The kernel has room for 64 threads and forgets each one when it ends.
 */
final class RealTimeCores {
    private static final String SWITCH = "/sys/rsc/rsc_boost";
    private static final int BIG_CORES = 0x10;

    private RealTimeCores() {
    }

    /** Adds the switch to what OriginOS has set for the thread. False when it cannot be read or does not hold. */
    static boolean add(int tid) {
        int flags = flags(tid);
        if (flags >= 0 && (flags & BIG_CORES) == 0) {
            write(tid, flags | BIG_CORES);
            flags = flags(tid);
        }
        return flags >= 0 && (flags & BIG_CORES) != 0;
    }

    /**
     * For threads that OriginOS sets nothing for, and whose setting the system may not read. The kernel refuses a value
     * that is there already, so this starts from zero, and its answer tells whether the switch holds.
     */
    static boolean set(int tid) {
        write(tid, 0);
        return write(tid, BIG_CORES);
    }

    private static boolean write(int tid, int flags) {
        return Sys.write(SWITCH, tid + " " + Integer.toHexString(flags));
    }

    /** The flags the kernel holds for a thread, or -1 when they cannot be read. */
    private static int flags(int tid) {
        String value = Sys.read("/proc/" + tid + "/rsc_boost").trim();
        return value.isEmpty() ? -1 : Integer.decode(value);
    }
}
