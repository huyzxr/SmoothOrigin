package com.huyzxr.smoothorigin;

import android.os.Process;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * While an app opens or closes, the launcher and SystemUI keep asking the window manager for something, and their
 * drawing stands still until the answer is there. The thread that answers takes over the real-time priority of the one
 * that asks, and just that makes the scheduler put it on a small core, where the same answer takes about twice as long.
 * This part keeps such answers on the big cores. Whoever asks with normal priority is answered as before.
 */
final class SystemAnswers implements Part {
    /** The system starts these threads one by one when it needs more of them, and keeps them. */
    private static final String ANSWERING = "binder:";

    private final Set<Integer> known = new HashSet<>();
    private int kept;

    @Override
    public State apply() {
        int system = Process.myPid();
        List<Integer> threads = Sys.threads(system);
        for (int tid : threads) {
            if (!known.contains(tid) && Sys.threadName(system, tid).startsWith(ANSWERING)) {
                known.add(tid);
                kept += RealTimeCores.set(tid) ? 1 : 0;
            }
        }
        return kept > 0 ? State.ACTIVE : State.UNAVAILABLE;
    }

    @Override
    public String details() {
        return " " + kept + " of " + known.size() + " threads";
    }
}
