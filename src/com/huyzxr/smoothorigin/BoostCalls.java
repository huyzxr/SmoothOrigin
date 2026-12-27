package com.huyzxr.smoothorigin;

import java.lang.reflect.Field;

/**
 * OriginOS asks its boost service for speed many times during every animation. When that service is switched off, each
 * request searches for it again and waits, often while it holds up the window manager. This part makes the requests
 * give up at once, the way they do in apps that may not use the service.
 */
final class BoostCalls implements Part {
    private final Field blocked = field("com.vivo.framework.vperf.VPerformance", "sIsUntrustedDomain");
    private final Field supported = field("com.vivo.framework.vperf.VPerfControl", "isSupport");
    private final boolean wasBlocked = blocked.getBoolean(null);
    private final boolean wasSupported = supported.getBoolean(null);

    BoostCalls() throws ReflectiveOperationException {
    }

    /** Whether there is something to do for the parts that step in while the service is off. */
    static State withoutService() throws ReflectiveOperationException {
        return switch (Sys.serviceState("vivo-vperf-hal-1-0")) {
            case "stopped" -> State.ACTIVE;
            case "running" -> State.RESTING;
            default -> State.NOT_NEEDED;
        };
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        State state = withoutService();
        boolean off = state == State.ACTIVE;
        blocked.setBoolean(null, wasBlocked || off);
        supported.setBoolean(null, wasSupported && !off);
        return state;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        blocked.setBoolean(null, wasBlocked);
        supported.setBoolean(null, wasSupported);
    }

    private static Field field(String owner, String name) throws ReflectiveOperationException {
        Field field = Class.forName(owner).getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
