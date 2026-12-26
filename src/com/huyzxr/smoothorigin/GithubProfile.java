package com.huyzxr.smoothorigin;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Public name, bio and picture of a GitHub user, always read fresh. */
record GithubProfile(String name, String bio, Bitmap picture) {

    /** Answers on a background thread, and not at all without a connection. */
    static void load(String user, Consumer<GithubProfile> answer) {
        new Thread(() -> {
            try {
                JSONObject json = new JSONObject(
                        new String(fetch("https://api.github.com/users/" + user), StandardCharsets.UTF_8));
                byte[] image = fetch(json.getString("avatar_url") + "&s=240");
                answer.accept(new GithubProfile(value(json, "name"), value(json, "bio"),
                        BitmapFactory.decodeByteArray(image, 0, image.length)));
            } catch (IOException | JSONException e) {
                // The card keeps the plain user name.
            }
        }, "GithubProfile").start();
    }

    private static String value(JSONObject json, String key) {
        return json.isNull(key) ? "" : json.optString(key).trim();
    }

    private static byte[] fetch(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Cache-Control", "no-cache");
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally {
            connection.disconnect();
        }
    }
}
