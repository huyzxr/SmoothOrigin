package com.huyzxr.smoothorigin;

/** Names shared by the app and by the part that runs inside the system. */
final class Config {
    /** Must match the manifest: tells the app whether the system still runs an older copy of the module. */
    static final int VERSION = 310;

    static final String LAUNCHER = "com.bbk.launcher2";
    static final String SYSTEM_SCOPE = "system";

    static final String PREFS = "smooth_origin_prefs";
    static final String KEY_THEME = "ui_theme";
    static final String KEY_LANG = "ui_lang";

    /** Broadcast from the app to the system part. Only an app signed with the same key holds the permission. */
    static final String ACTION = "com.huyzxr.smoothorigin.CONTROL";
    static final String PERMISSION = "com.huyzxr.smoothorigin.permission.CONTROL";
    static final String COMMAND = "command";
    static final String STATUS = "status";
    static final String RESTART_LAUNCHER = "restart_launcher";

    /** The answer: result code ANSWERED and these extras. */
    static final int ANSWERED = 1;
    static final String REPLY_VERSION = "version";
    /** False when the display service had to stay where the scheduler puts it. */
    static final String REPLY_DISPLAY = "display";
    static final String REPLY_CORES = "cores";
    static final String REPLY_THREADS = "threads";
    static final String REPLY_PROBLEM = "problem";

    private Config() {
    }
}
