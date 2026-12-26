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

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntPredicate;

import io.github.libxposed.api.XposedModule;

/**
 * Runs inside system_server. Two SurfaceFlinger threads put every frame together and wait for the display service in
 * between. The scheduler leaves all of them on the small cores, where a frame takes longer than a 144 Hz display allows.
 * The engine keeps them on the big cores. OriginOS moves the first two with the same call, but only for split screen.
 */
final class Engine {
    private static final String TAG = "SmoothOrigin";
    private static final String COMPOSITOR = "/system/bin/surfaceflinger";
    private static final String DRAWING_THREAD = "RenderEngine";
    private static final String DISPLAY_FOLDER = "/vendor/bin/hw/";
    private static final String DISPLAY_SERVICE = "composer";
    private static final long RETRY_MS = 3000;
    private static final int MAX_TRIES = 60;

    private record Worker(String name, int pid, int tid) {
        String cores() {
            for (String line : read("/proc/" + pid + "/task/" + tid + "/status").split("\n")) {
                if (line.startsWith("Cpus_allowed_list:")) {
                    return line.substring(line.indexOf(':') + 1).trim();
                }
            }
            return "?";
        }
    }

    final ClassLoader loader;
    private final XposedModule module;
    private final HandlerThread thread = new HandlerThread(TAG);
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            try {
                receive(intent, this);
            } catch (Throwable t) {
                log("Broadcast failed", t);
            }
        }
    };

    private Handler handler;
    private Context context;
    private Method setAffinity;
    private String problem;
    private boolean displayMoved;
    private int compositor;
    private int display;
    private int tries;

    Engine(XposedModule module, ClassLoader loader) {
        this.module = module;
        this.loader = loader;
    }

    void start(long delayMs) {
        // An error here must never take the system down with it.
        thread.setUncaughtExceptionHandler((dead, error) -> log("The engine stopped", error));
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.postDelayed(this::connect, delayMs);
    }

    /** Hands over to a newer copy of the module. The threads keep their cores until that copy decides. */
    void stop() {
        thread.quit();
        if (context != null) {
            context.unregisterReceiver(receiver);
        }
    }

    /** Repeats until the system is far enough to register a receiver. */
    private void connect() {
        try {
            Context system = systemContext();
            IntentFilter filter = new IntentFilter(Config.ACTION);
            filter.addAction(Intent.ACTION_SCREEN_ON);
            system.registerReceiver(receiver, filter, Config.PERMISSION, handler,
                    Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_EXPORTED : 0);
            context = system;
        } catch (Throwable t) {
            if (++tries < MAX_TRIES) {
                handler.postDelayed(this::connect, RETRY_MS);
            } else {
                log("The system never became ready", t);
            }
            return;
        }
        followSplitScreen();
        apply();
        log("Ready, " + String.join(", ", describe().getStringArray(Config.REPLY_THREADS)), null);
    }

    private void receive(Intent intent, BroadcastReceiver call) {
        if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
            apply();
            return;
        }
        if (Config.RESTART_LAUNCHER.equals(intent.getStringExtra(Config.COMMAND))) {
            restartLauncher();
        }
        if (call.isOrderedBroadcast()) {
            call.setResultCode(Config.ANSWERED);
            call.setResultExtras(describe());
        }
    }

    private void apply() {
        problem = null;
        try {
            if (setAffinity == null) {
                Method m = Class.forName("com.vivo.services.qos.util.JniUtils", true, loader)
                        .getDeclaredMethod("setThreadAffinity", int.class, int[].class);
                m.setAccessible(true);
                setAffinity = m;
            }
            int[] cores = bigCores();
            for (Worker worker : workers()) {
                if (!move(worker, cores)) {
                    problem = worker.name + ": setThreadAffinity failed";
                }
            }
            // Vendor rules may keep the display service out of reach. Everything else works without it.
            List<Worker> service = displayWorkers();
            displayMoved = !service.isEmpty();
            for (Worker worker : service) {
                displayMoved &= move(worker, cores);
            }
        } catch (Throwable t) {
            problem = String.valueOf(t.getCause() == null ? t : t.getCause());
            log("The threads could not be moved", t);
        }
    }

    private boolean move(Worker worker, int[] cores) throws ReflectiveOperationException {
        return Integer.valueOf(0).equals(setAffinity.invoke(null, worker.tid, cores));
    }

    private Bundle describe() {
        List<String> threads = new ArrayList<>();
        String cores = "";
        for (Worker worker : workers()) {
            cores = worker.cores();
            threads.add(worker.name + " " + worker.tid + ": " + cores);
        }
        for (Worker worker : displayWorkers()) {
            threads.add("display " + worker.name + " " + worker.tid + ": " + worker.cores());
        }
        Bundle reply = new Bundle();
        reply.putInt(Config.REPLY_VERSION, Config.VERSION);
        reply.putBoolean(Config.REPLY_DISPLAY, displayMoved);
        reply.putString(Config.REPLY_CORES, cores);
        reply.putStringArray(Config.REPLY_THREADS, threads.toArray(new String[0]));
        reply.putString(Config.REPLY_PROBLEM, cores.isEmpty() ? "SurfaceFlinger not found" : problem);
        return reply;
    }

    /** When a split screen animation ends, OriginOS spreads the same threads over all cores again. */
    private void followSplitScreen() {
        try {
            Method boost = Class.forName("com.vivo.services.qos.policy.list.MultiTaskPerformancePolicy", false, loader)
                    .getDeclaredMethod("boostSurfaceflinger", boolean.class, int.class);
            module.hook(boost).intercept(chain -> {
                Object result = chain.proceed();
                if (Boolean.FALSE.equals(chain.getArg(0))) {
                    handler.post(this::apply);
                }
                return result;
            });
        } catch (Throwable t) {
            log("No split screen boost in this version", t);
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

    private List<Worker> workers() {
        if (!isCompositor(compositor)) {
            compositor = find(Engine::isCompositor);
        }
        List<Worker> found = new ArrayList<>();
        for (int tid : numbersIn("/proc/" + compositor + "/task")) {
            String name = read("/proc/" + compositor + "/task/" + tid + "/comm").trim();
            if (tid == compositor || DRAWING_THREAD.equals(name)) {
                found.add(new Worker(name, compositor, tid));
            }
        }
        return found;
    }

    /** The main thread and the ones that answer SurfaceFlinger. Later ones start from these and inherit their cores. */
    private List<Worker> displayWorkers() {
        if (!isDisplay(display)) {
            display = find(Engine::isDisplay);
        }
        List<Worker> found = new ArrayList<>();
        for (int tid : numbersIn("/proc/" + display + "/task")) {
            String name = read("/proc/" + display + "/task/" + tid + "/comm").trim();
            if (tid == display || name.startsWith("binder:") || name.startsWith("HwBinder:")) {
                found.add(new Worker(name, display, tid));
            }
        }
        return found;
    }

    private static int find(IntPredicate wanted) {
        for (int pid : numbersIn("/proc")) {
            if (wanted.test(pid)) {
                return pid;
            }
        }
        return 0;
    }

    private static boolean isCompositor(int pid) {
        return COMPOSITOR.equals(program(pid));
    }

    private static boolean isDisplay(int pid) {
        String program = program(pid);
        return program.startsWith(DISPLAY_FOLDER) && program.contains(DISPLAY_SERVICE);
    }

    /** Path a process was started with, without its arguments. */
    private static String program(int pid) {
        String line = read("/proc/" + pid + "/cmdline");
        int end = line.indexOf('\0');
        return end < 0 ? line : line.substring(0, end);
    }

    /** The cores faster than the slowest group, for example 3 to 7, or all of them if there is only one group. */
    private static int[] bigCores() {
        List<Integer> speed = new ArrayList<>();
        for (int cpu = 0; new File("/sys/devices/system/cpu/cpu" + cpu).exists(); cpu++) {
            speed.add(Integer.parseInt(read("/sys/devices/system/cpu/cpu" + cpu + "/cpu_capacity").trim()));
        }
        int slowest = Collections.min(speed);
        boolean mixed = Collections.max(speed) > slowest;
        List<Integer> cores = new ArrayList<>();
        for (int cpu = 0; cpu < speed.size(); cpu++) {
            if (!mixed || speed.get(cpu) > slowest) {
                cores.add(cpu);
            }
        }
        return cores.stream().mapToInt(Integer::intValue).toArray();
    }

    private static List<Integer> numbersIn(String folder) {
        List<Integer> numbers = new ArrayList<>();
        String[] names = new File(folder).list();
        for (String name : names == null ? new String[0] : names) {
            if (name.chars().allMatch(Character::isDigit)) {
                numbers.add(Integer.parseInt(name));
            }
        }
        return numbers;
    }

    /** First 4 KB of a small system file, or nothing if it is gone. */
    private static String read(String path) {
        try (FileInputStream in = new FileInputStream(path)) {
            byte[] buffer = new byte[4096];
            int length = in.read(buffer);
            return length > 0 ? new String(buffer, 0, length, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            return "";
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
