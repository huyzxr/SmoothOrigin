package com.huyzxr.smoothorigin;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedModule;

/** Runs inside system_server: applies the improvements, keeps them in place and answers the app. */
final class Engine {
    private static final String TAG = "SmoothOrigin";
    private static final long RETRY_MS = 3000;
    private static final int MAX_TRIES = 60;
    private static final long REFRESH_MS = 60_000;
    private static final long STOP_MS = 2000;

    private interface Maker {
        Part make() throws Exception;
    }

    /** One improvement, how it went last time, and its name in the log. */
    private static final class Entry {
        final String name;
        Part part;
        Part.State state;

        Entry(String name) {
            this.name = name;
        }
    }

    private final XposedModule module;
    private final ClassLoader system;
    private final List<Entry> entries = new ArrayList<>();
    private final HandlerThread thread = new HandlerThread(TAG);
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                if (Config.RESTART_LAUNCHER.equals(intent.getStringExtra(Config.COMMAND))) {
                    restartLauncher();
                }
                applyAll();
                if (isOrderedBroadcast()) {
                    setResultCode(Config.ANSWERED);
                    setResultExtras(describe());
                }
            } catch (Throwable t) {
                log("Broadcast failed", t);
            }
        }
    };

    private Handler handler;
    private Context context;
    private int tries;

    Engine(XposedModule module, ClassLoader system) {
        this.module = module;
        this.system = system;
    }

    void start(long delayMs) {
        // An error here must never take the system down with it.
        thread.setUncaughtExceptionHandler((dead, error) -> log("The engine stopped", error));
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.postDelayed(this::connect, delayMs);
    }

    /** Hands over to a newer copy of the module, which starts from the phone's own values. */
    void stop() {
        thread.quit();
        try {
            thread.join(STOP_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (context != null) {
            context.unregisterReceiver(receiver);
        }
        for (Entry entry : entries) {
            try {
                entry.part.undo();
            } catch (Throwable t) {
                log(entry.name + " could not be undone", t);
            }
        }
    }

    /** Repeats until the system is far enough to register a receiver. */
    private void connect() {
        try {
            Context ready = systemContext();
            ready.registerReceiver(receiver, new IntentFilter(Config.ACTION), Config.PERMISSION, handler,
                    Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_EXPORTED : 0);
            context = ready;
        } catch (Throwable t) {
            if (++tries < MAX_TRIES) {
                handler.postDelayed(this::connect, RETRY_MS);
            } else {
                log("The system never became ready", t);
            }
            return;
        }
        // The app lists them in this order.
        add("frame threads", () -> new FrameThreads(module, system));
        add("display service", DisplayService::new);
        add("launcher priority", () -> new LauncherPriority(module, system));
        add("system answers", SystemAnswers::new);
        add("boost calls", () -> new BoostCalls(module, system));
        add("message statistics", MessageStatistics::new);
        add("slow dimming", () -> new SlowDimming(module, system));
        add("drawing threads", () -> new DrawingThreads(module, system));
        add("direct touch", () -> new DirectTouch(module, system));
        add("window reports", () -> new WindowReports(module, system));
        add("debug lines", DebugLines::new);
        add("volume keys", () -> new VolumeKeys(module, system));
        add("audio permissions", () -> new AudioPermissions(module, system));
        refresh();
    }

    private void add(String name, Maker maker) {
        Entry entry = new Entry(name);
        try {
            entry.part = maker.make();
        } catch (Throwable t) {
            log(name + " does not fit this phone", t);
            entry.part = () -> Part.State.UNAVAILABLE;
        }
        entries.add(entry);
    }

    private void refresh() {
        applyAll();
        handler.postDelayed(this::refresh, REFRESH_MS);
    }

    /** Only changes are logged. */
    private void applyAll() {
        for (Entry entry : entries) {
            try {
                Part.State state = entry.part.apply();
                if (state != entry.state) {
                    entry.state = state;
                    log(entry.name + ": " + state + entry.part.details(), null);
                }
            } catch (Throwable t) {
                if (entry.state != Part.State.UNAVAILABLE) {
                    entry.state = Part.State.UNAVAILABLE;
                    log(entry.name + " failed", t);
                }
            }
        }
    }

    private Bundle describe() {
        int[] states = new int[entries.size()];
        StringBuilder details = new StringBuilder();
        for (int i = 0; i < states.length; i++) {
            Entry entry = entries.get(i);
            states[i] = entry.state.ordinal();
            details.append(entry.name).append(": ").append(entry.state).append(entry.part.details()).append("; ");
        }
        boolean thermalKiller = isThermalKillerWorking();
        details.append("thermal killer: ").append(thermalKiller);
        Bundle reply = new Bundle();
        reply.putInt(Config.REPLY_VERSION, Config.VERSION);
        reply.putIntArray(Config.REPLY_STATES, states);
        reply.putBoolean(Config.REPLY_THERMAL_KILLER, thermalKiller);
        reply.putString(Config.REPLY_DETAILS, details.toString());
        return reply;
    }

    /** When it cannot be told, the app does not ask for something that may be there. */
    private boolean isThermalKillerWorking() {
        try {
            return ThermalKiller.isWorking();
        } catch (ReflectiveOperationException e) {
            log("The thermal services could not be checked", e);
            return true;
        }
    }

    private void restartLauncher() {
        try {
            ActivityManager.class.getMethod("forceStopPackage", String.class)
                    .invoke(context.getSystemService(ActivityManager.class), Config.LAUNCHER);
        } catch (Throwable t) {
            log("The launcher could not be restarted", t);
        }
    }

    private static Context systemContext() throws ReflectiveOperationException {
        Class<?> type = Class.forName("android.app.ActivityThread");
        Object current = type.getMethod("currentActivityThread").invoke(null);
        return (Context) type.getMethod("getSystemContext").invoke(current);
    }

    private void log(String message, Throwable t) {
        module.log(t == null ? Log.INFO : Log.WARN, TAG, message, t);
    }
}
