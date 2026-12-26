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

    /** False as well on a phone that never had the service. */
    static boolean isServiceOff() throws ReflectiveOperationException {
        return "stopped".equals(Class.forName("android.os.SystemProperties")
                .getMethod("get", String.class).invoke(null, "init.svc.vivo-vperf-hal-1-0"));
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        boolean off = isServiceOff();
        blocked.setBoolean(null, wasBlocked || off);
        supported.setBoolean(null, wasSupported && !off);
        return off ? State.ACTIVE : State.NOT_NEEDED;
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
