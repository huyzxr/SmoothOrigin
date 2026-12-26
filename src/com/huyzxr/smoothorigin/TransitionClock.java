package com.huyzxr.smoothorigin;

/** Tells whether apps are being opened and closed in quick succession. */
final class TransitionClock {
    /** One transition builds up to three objects right after each other; together they count once. */
    static final long SAME_MS = 80;
    static final long RAPID_MS = 1400;

    private long started = Long.MIN_VALUE / 2;
    private boolean rapid;

    synchronized boolean isRapid(long now) {
        long passed = now - started;
        if (passed >= SAME_MS) {
            rapid = passed < RAPID_MS;
            started = now;
        }
        return rapid;
    }
}
