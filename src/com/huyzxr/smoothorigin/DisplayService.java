package com.huyzxr.smoothorigin;

/**
 * SurfaceFlinger waits for the display service in every frame. Android does not let anyone move that service's threads,
 * but the kernel of OriginOS has a switch of its own that keeps a real-time thread on the big cores.
 */
final class DisplayService implements Part {
    private static final String FOLDER = "/vendor/bin/hw/";
    private static final String NAME = "composer";
    /** Where the scheduling policy stands in "stat", counted from the first value after the thread name. */
    private static final int POLICY = 38;

    private int pid;
    private int moved;
    private int threads;

    @Override
    public State apply() {
        pid = Sys.find(pid, program -> program.startsWith(FOLDER) && program.contains(NAME));
        moved = 0;
        threads = 0;
        for (int tid : Sys.threads(pid)) {
            if (isRealTime(tid)) {
                threads++;
                moved += RealTimeCores.add(tid) ? 1 : 0;
            }
        }
        return moved > 0 ? State.ACTIVE : State.UNAVAILABLE;
    }

    @Override
    public String details() {
        return " " + moved + " of " + threads + " threads";
    }

    /** Only these threads work on frames, and only for them the kernel looks at the switch. */
    private boolean isRealTime(int tid) {
        String line = Sys.read("/proc/" + pid + "/task/" + tid + "/stat");
        String[] values = line.substring(line.lastIndexOf(')') + 1).trim().split(" ");
        return values.length > POLICY && (values[POLICY].equals("1") || values[POLICY].equals("2"));
    }
}
