package com.huyzxr.smoothorigin;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Small files in /proc and /sys, and the processes behind them. */
final class Sys {
    private Sys() {
    }

    /** First 4 KB of a file, or nothing if it is gone. */
    static String read(String path) {
        try (FileInputStream in = new FileInputStream(path)) {
            byte[] buffer = new byte[4096];
            int length = in.read(buffer);
            return length > 0 ? new String(buffer, 0, length, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** False when the kernel refuses the text. */
    static boolean write(String path, String text) {
        try (FileOutputStream out = new FileOutputStream(path)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** What init says about a service: running, stopped, or nothing when the phone does not have it. */
    static String serviceState(String service) throws ReflectiveOperationException {
        return (String) Class.forName("android.os.SystemProperties")
                .getMethod("get", String.class).invoke(null, "init.svc." + service);
    }

    static List<Integer> threads(int pid) {
        return numbersIn("/proc/" + pid + "/task");
    }

    static String threadName(int pid, int tid) {
        return read("/proc/" + pid + "/task/" + tid + "/comm").trim();
    }

    /** The threads of a process by name. Of several with the same name it is the last one. */
    static Map<String, Integer> threadsByName(int pid) {
        Map<String, Integer> threads = new HashMap<>();
        for (int tid : threads(pid)) {
            threads.put(threadName(pid, tid), tid);
        }
        return threads;
    }

    /** The process whose program matches, or 0. The one found last time is tried first. */
    static int find(int last, Predicate<String> program) {
        if (program.test(program(last))) {
            return last;
        }
        for (int pid : numbersIn("/proc")) {
            if (program.test(program(pid))) {
                return pid;
            }
        }
        return 0;
    }

    /** Path a process was started with, without its arguments. */
    private static String program(int pid) {
        String line = read("/proc/" + pid + "/cmdline");
        int end = line.indexOf('\0');
        return end < 0 ? line : line.substring(0, end);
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
}
