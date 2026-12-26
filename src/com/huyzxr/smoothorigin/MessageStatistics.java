package com.huyzxr.smoothorigin;

import android.os.Looper;

import java.lang.reflect.Field;

/**
 * Android times every message inside the system. All threads share one lock for that bookkeeping: while six apps were
 * opened and closed in turn, they had to wait for it more than 1200 times. Only a report for developers reads the
 * numbers.
 */
final class MessageStatistics implements Part {
    private final Field observer = Looper.class.getDeclaredField("sObserver");
    private final Class<?> statistics = Class.forName("com.android.internal.os.LooperStats");
    private Object original;

    MessageStatistics() throws ReflectiveOperationException {
        observer.setAccessible(true);
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        Object current = observer.get(null);
        if (statistics.isInstance(current)) {
            original = current;
            observer.set(null, null);
            current = null;
        }
        return current == null ? State.ACTIVE : State.UNAVAILABLE;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        if (original != null) {
            observer.set(null, original);
        }
    }
}
