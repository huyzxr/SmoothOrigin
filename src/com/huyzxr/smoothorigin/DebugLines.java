package com.huyzxr.smoothorigin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * vivo's additions to Android write down nearly every step they take: about 1500 lines a second while the home screen
 * moves. The threads that draw write them, and so does the window manager while others wait for it, but only vivo's own
 * developers read them. The log library of OriginOS can drop just these lines before they are written, and the system
 * is allowed to turn that on. vivo leaves it off.
 */
final class DebugLines implements Part {
    private static final String LIBRARY = "/system/lib64/liblog.so";
    private static final String FILTER = "persist.log.vlog.filter";
    /** Setting, value that stops the lines, value that lets them through. */
    private static final String[][] SETTINGS = {
            {FILTER, "1", "0"},
            // The drawing thread notes every picture inside another one. Its warnings stay.
            {"log.tag.HWUI", "I", ""},
            // The thread that composes the screen notes every picture that needs the graphics chip.
            {"log.tag.HWComposer", "W", ""}};

    private final Class<?> properties = Class.forName("android.os.SystemProperties");

    DebugLines() throws ReflectiveOperationException, IOException {
        String library = new String(Files.readAllBytes(Paths.get(LIBRARY)), StandardCharsets.ISO_8859_1);
        if (!library.contains(FILTER)) {
            throw new NoSuchFieldException("The log library has no filter");
        }
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        for (String[] setting : SETTINGS) {
            if (!setting[1].equals(get(setting[0]))) {
                set(setting[0], setting[1]);
            }
        }
        return State.ACTIVE;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        for (String[] setting : SETTINGS) {
            set(setting[0], setting[2]);
        }
    }

    private String get(String name) throws ReflectiveOperationException {
        return (String) properties.getMethod("get", String.class).invoke(null, name);
    }

    /** Throws when the system is not allowed to change the setting. */
    private void set(String name, String value) throws ReflectiveOperationException {
        properties.getMethod("set", String.class, String.class).invoke(null, name, value);
    }
}
