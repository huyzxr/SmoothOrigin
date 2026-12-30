package com.huyzxr.smoothorigin;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The newest release of this app on GitHub. A push alone does not count: only a release has a file to install. */
record Release(String version) {
    /** Leads on to the newest release, for example to .../releases/tag/v3.4.0. */
    static final String PAGE = "https://github.com/huyzxr/SmoothOrigin/releases/latest";
    private static final Pattern TAG = Pattern.compile("/releases/tag/v(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})$");

    /**
     * Answers on a background thread, and not at all without a connection. It only looks where the page leads to:
     * GitHub's API answers 60 times an hour, and all phones behind the same address have to share that.
     */
    static void load(Consumer<Release> answer) {
        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(PAGE).openConnection();
                connection.setRequestMethod("HEAD");
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(6000);
                Release newest = at(connection.getHeaderField("Location"));
                connection.disconnect();
                if (newest != null) {
                    answer.accept(newest);
                }
            } catch (IOException e) {
                // The app says nothing about new versions.
            }
        }, "Release").start();
    }

    /** Null when the address is not that of a release, or when the tag is not a plain version number. */
    static Release at(String address) {
        Matcher tag = TAG.matcher(address == null ? "" : address);
        return tag.find() ? new Release(tag.group(1)) : null;
    }

    boolean isNewerThan(String installed) {
        return number(version) > number(installed);
    }

    /** Part by part, so that 3.10.0 comes after 3.9.0. A trial may have a name behind the numbers, as in 3.6.5-trial. */
    private static int number(String version) {
        int number = 0;
        for (String part : version.replaceFirst("-.*", "").split("\\.")) {
            number = number * 1000 + Integer.parseInt(part);
        }
        return number;
    }
}
