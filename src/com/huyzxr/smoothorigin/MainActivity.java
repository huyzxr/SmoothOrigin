package com.huyzxr.smoothorigin;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** The settings screen: shows whether the module works, and holds the look of the app itself. */
public final class MainActivity extends Activity {
    private static final String AUTHOR = "huyzxr";
    private static final List<String> SCOPE = List.of(Config.SYSTEM_SCOPE);
    private static final int THEME_LIGHT = 1;
    private static final int THEME_DARK = 2;
    /** LSPosed connects a moment after the app has started. */
    private static final long CONNECT_MS = 1500;

    private static final int GREEN = 0xFF10B981;
    private static final int AMBER = 0xFFF59E0B;
    private static final int RED = 0xFFEF4444;

    private static volatile XposedService service;
    private static volatile WeakReference<MainActivity> visible = new WeakReference<>(null);

    static {
        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService bound) {
                service = bound;
                refreshVisible();
            }

            @Override
            public void onServiceDied(XposedService dead) {
                service = null;
                refreshVisible();
            }
        });
    }

    private SharedPreferences prefs;
    private AppStrings text;
    private Context themed;
    private long openedAt;

    private int background;
    private int surface;
    private int raised;
    private int border;
    private int strong;
    private int soft;
    private int accent;

    private View statusDot;
    private TextView statusTitle;
    private TextView statusText;
    private TextView statusButton;
    private TextView avatar;
    private TextView authorName;
    private TextView authorBio;

    private static void refreshVisible() {
        MainActivity activity = visible.get();
        if (activity != null) {
            activity.runOnUiThread(activity::refresh);
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);
        openedAt = SystemClock.uptimeMillis();
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = new WeakReference<>(this);
        refresh();
        loadProfile();
    }

    // ---- the system part ----

    private void refresh() {
        ask(Config.STATUS, this::showStatus);
    }

    /** Sends a command to the system part. The answer is null when nothing is listening there. */
    private void ask(String command, Consumer<Bundle> answer) {
        Intent intent = new Intent(Config.ACTION)
                .setPackage("android")
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(Config.COMMAND, command);
        sendOrderedBroadcast(intent, null, new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent sent) {
                if (!isDestroyed()) {
                    answer.accept(getResultCode() == Config.ANSWERED ? getResultExtras(false) : null);
                }
            }
        }, null, 0, null, null);
    }

    private void showStatus(Bundle reply) {
        if (reply != null && reply.getInt(Config.REPLY_VERSION) == Config.VERSION) {
            if (service != null && !isInScope()) {
                status(AMBER, text.noScope, text.noScopeText, this::askForScope);
            } else {
                showParts(reply.getIntArray(Config.REPLY_STATES));
            }
        } else if (service != null) {
            if (isInScope()) {
                status(AMBER, text.restart, text.restartText, null);
            } else {
                status(AMBER, text.noScope, text.noScopeText, this::askForScope);
            }
        } else if (SystemClock.uptimeMillis() - openedAt < CONNECT_MS) {
            status(soft, text.checking, "", null);
            statusTitle.postDelayed(this::refresh, CONNECT_MS);
        } else {
            status(AMBER, text.noModule, text.noModuleText, null);
        }
    }

    /** One line for each improvement. */
    private void showParts(int[] states) {
        StringBuilder lines = new StringBuilder();
        boolean some = false;
        boolean all = true;
        for (int i = 0; i < states.length; i++) {
            Part.State state = Part.State.values()[states[i]];
            some |= state == Part.State.ACTIVE;
            all &= state != Part.State.UNAVAILABLE;
            lines.append(i == 0 ? "" : "\n").append(state == Part.State.ACTIVE ? "✓  " : "–  ").append(text.parts[i]);
            if (state != Part.State.ACTIVE) {
                lines.append(" (").append(state == Part.State.NOT_NEEDED ? text.notNeeded : text.notPossible).append(')');
            }
        }
        status(all ? GREEN : some ? AMBER : RED, all ? text.on : some ? text.partly : text.unsupported,
                lines.toString(), null);
    }

    private static boolean isInScope() {
        try {
            return service.getScope().containsAll(SCOPE);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void askForScope() {
        try {
            service.requestScope(SCOPE, new XposedService.OnScopeEventListener() {
                @Override
                public void onScopeRequestApproved(List<String> approved) {
                    refreshVisible();
                }
            });
        } catch (RuntimeException e) {
            refresh();
        }
    }

    private void restartLauncher() {
        ask(Config.RESTART_LAUNCHER, reply -> {
            if (reply != null) {
                Toast.makeText(this, text.launcherDone, Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, text.launcherByHand, Toast.LENGTH_LONG).show();
            open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + Config.LAUNCHER)));
        });
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ---- the screen ----

    private void build() {
        text = AppStrings.of(prefs.getInt(Config.KEY_LANG, 0));
        boolean dark = isDark();
        themed = new ContextThemeWrapper(this, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        background = dark ? 0xFF0D0F14 : 0xFFF4F6F9;
        surface = dark ? 0xFF171A21 : 0xFFFFFFFF;
        raised = dark ? 0xFF212530 : 0xFFEDF1F7;
        border = dark ? 0xFF272C38 : 0xFFE2E8F0;
        strong = dark ? 0xFFF8FAFC : 0xFF0F172A;
        soft = dark ? 0xFF94A3B8 : 0xFF64748B;
        accent = dark ? 0xFF38BDF8 : 0xFF0284C7;

        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout page = column();
        page.setPadding(dp(16), dp(18), dp(16), dp(24));
        page.addView(header());
        addCard(page, statusCard());
        addCard(page, appearanceCard());
        addCard(page, button(text.launcherButton, surface, strong, this::restartLauncher));
        addCard(page, authorCard());

        ScrollView scroll = new ScrollView(themed);
        scroll.setBackgroundColor(background);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        scroll.addView(page);
        setContentView(scroll);
        status(soft, text.checking, "", null);
    }

    private boolean isDark() {
        return switch (prefs.getInt(Config.KEY_THEME, 0)) {
            case THEME_LIGHT -> false;
            case THEME_DARK -> true;
            default -> (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        };
    }

    private View header() {
        LinearLayout names = column();
        names.addView(label("SmoothOrigin", 26, strong, true));
        names.addView(label(text.subtitle, 13, soft, false));
        TextView version = label("v" + versionName(), 12, accent, true);
        version.setPadding(dp(10), dp(5), dp(10), dp(5));
        version.setBackground(shape(raised, 12));
        return row(names, version);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private LinearLayout statusCard() {
        statusDot = new View(themed);
        LinearLayout.LayoutParams dot = new LinearLayout.LayoutParams(dp(10), dp(10));
        dot.rightMargin = dp(10);
        statusTitle = label("", 16, strong, true);
        LinearLayout title = new LinearLayout(themed);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.addView(statusDot, dot);
        title.addView(statusTitle);
        statusText = label("", 13, soft, false);
        statusText.setPadding(0, dp(6), 0, 0);
        statusText.setLineSpacing(dp(4), 1);
        statusButton = button(text.noScopeButton, raised, accent, null);
        LinearLayout.LayoutParams below = fullWidth();
        below.topMargin = dp(12);

        LinearLayout card = card();
        card.addView(title);
        card.addView(statusText);
        card.addView(statusButton, below);
        return card;
    }

    private void status(int color, String title, String description, Runnable action) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        statusDot.setBackground(dot);
        statusTitle.setText(title);
        statusText.setText(description);
        statusText.setVisibility(description.isEmpty() ? View.GONE : View.VISIBLE);
        statusButton.setVisibility(action == null ? View.GONE : View.VISIBLE);
        statusButton.setOnClickListener(action == null ? null : view -> action.run());
    }

    private LinearLayout appearanceCard() {
        LinearLayout card = card();
        card.addView(label(text.theme, 14, strong, false));
        card.addView(choices(Config.KEY_THEME, text.system, text.light, text.dark), spaced());
        card.addView(label(text.language, 14, strong, false));
        LinearLayout.LayoutParams last = fullWidth();
        last.topMargin = dp(8);
        card.addView(choices(Config.KEY_LANG, text.system, "VI", "EN", "中文", "RU"), last);
        return card;
    }

    /** A row of options; the position is what gets saved. */
    private View choices(String key, String... names) {
        int selected = prefs.getInt(key, 0);
        LinearLayout bar = new LinearLayout(themed);
        bar.setPadding(dp(3), dp(3), dp(3), dp(3));
        bar.setBackground(shape(raised, 12));
        for (int i = 0; i < names.length; i++) {
            int position = i;
            TextView option = label(names[i], 13, i == selected ? accent : soft, i == selected);
            option.setGravity(Gravity.CENTER);
            option.setSingleLine(true);
            option.setPadding(dp(4), dp(9), dp(4), dp(9));
            option.setBackground(i == selected ? shape(surface, 9) : null);
            option.setOnClickListener(view -> {
                prefs.edit().putInt(key, position).apply();
                build();
                refresh();
                loadProfile();
            });
            // Every option gets the room its text needs, the rest is shared.
            bar.addView(option, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        }
        return bar;
    }

    private LinearLayout authorCard() {
        avatar = label(AUTHOR.substring(0, 1).toUpperCase(Locale.ROOT), 20, accent, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(raised, 25));
        avatar.setClipToOutline(true);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(dp(50), dp(50));
        size.rightMargin = dp(12);
        authorName = label("@" + AUTHOR, 16, strong, true);
        authorBio = label("github.com/" + AUTHOR, 13, soft, false);
        LinearLayout words = column();
        words.addView(authorName);
        words.addView(authorBio);
        LinearLayout line = row(words, label("↗", 17, accent, true));
        line.addView(avatar, 0, size);

        LinearLayout card = card();
        card.addView(line);
        card.setOnClickListener(view ->
                open(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + AUTHOR))));
        return card;
    }

    /** Fetched every time the screen is shown, so a new picture on GitHub appears here too. */
    private void loadProfile() {
        TextView picture = avatar;
        TextView name = authorName;
        TextView bio = authorBio;
        GithubProfile.load(AUTHOR, profile -> runOnUiThread(() -> {
            if (profile.picture() != null) {
                picture.setText("");
                picture.setForeground(new BitmapDrawable(getResources(), profile.picture()));
            }
            if (!profile.name().isEmpty()) {
                name.setText(profile.name() + " (@" + AUTHOR + ")");
            }
            if (!profile.bio().isEmpty()) {
                bio.setText(profile.bio());
            }
        }));
    }

    // ---- building blocks ----

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(themed);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    /** The first view takes the free width, the second keeps its own size. */
    private LinearLayout row(View wide, View narrow) {
        LinearLayout row = new LinearLayout(themed);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams fill = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        fill.rightMargin = dp(12);
        row.addView(wide, fill);
        row.addView(narrow);
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(shape(surface, 18));
        return card;
    }

    private void addCard(LinearLayout page, View card) {
        LinearLayout.LayoutParams params = fullWidth();
        params.topMargin = dp(12);
        page.addView(card, params);
    }

    private TextView label(String words, float size, int color, boolean bold) {
        TextView label = new TextView(themed);
        label.setText(words);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return label;
    }

    private TextView button(String words, int fill, int color, Runnable action) {
        TextView button = label(words, 14.5f, color, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12), dp(13), dp(12), dp(13));
        button.setBackground(shape(fill, 16));
        button.setOnClickListener(action == null ? null : view -> action.run());
        return button;
    }

    private GradientDrawable shape(int fill, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), border);
        return shape;
    }

    private static LinearLayout.LayoutParams fullWidth() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams params = fullWidth();
        params.topMargin = dp(8);
        params.bottomMargin = dp(10);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
