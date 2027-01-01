package com.huyzxr.smoothorigin;

/** One improvement. The engine applies it again every minute, because the system may have undone it. */
interface Part {
    /** The app receives the position, so the order must stay. IDLE waits for an accessibility app that needs the part. */
    enum State { ACTIVE, NOT_NEEDED, UNAVAILABLE, RESTING, IDLE }

    State apply() throws ReflectiveOperationException;

    /** Puts the phone's own values back before a newer copy of the module takes over. */
    default void undo() throws ReflectiveOperationException {
    }

    /** What happened so far, for a look from the shell. */
    default String details() {
        return "";
    }
}
