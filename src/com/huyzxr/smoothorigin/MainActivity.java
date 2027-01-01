package com.huyzxr.smoothorigin;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.Consumer;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/** Asks the part inside the system how it is doing and shows the answer. The page itself is in Screen. */
public final class MainActivity extends Activity implements Screen.Actions {
    private static final String AUTHOR = "huyzxr";
    private static final List<String> SCOPE = List.of(Config.SYSTEM_SCOPE);
    private static final int THEME_LIGHT = 1;
    private static final int THEME_DARK = 2;
    /** LSPosed connects a moment after the app has started. */
    private static final long CONNECT_MS = 1500;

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
    private Screen screen;
    private long openedAt;
    /** What GitHub answered, so that a page built anew has it at once. */
    private GithubProfile profile;
    private Release release;
    private Intro intro;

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
        // Only on a fresh start: not when the page is rebuilt after a turn of the phone or a return to the app.
        if (state == null && ValueAnimator.areAnimatorsEnabled()) {
            playIntro();
        }
    }

    @Override
    protected void onStop() {
        if (intro != null) {
            intro.cutShort();
        }
        super.onStop();
    }

    private void playIntro() {
        Screen page = screen;
        page.prepareEntrance();
        intro = new Intro(this, page.statusView(), page::statusLook, page.statusCorner(), text.subtitle,
                new Intro.Listener() {
                    @Override
                    public void landing() {
                        colorBars(isDark(prefs.getInt(Config.KEY_THEME, 0)), screen.background());
                        page.enterPage();
                    }

                    @Override
                    public void done(boolean cutShort) {
                        intro = null;
                        colorBars(isDark(prefs.getInt(Config.KEY_THEME, 0)), screen.background());
                        if (cutShort) {
                            page.showAll();
                        } else {
                            page.enterStatus();
                        }
                    }
                });
        addContentView(intro, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        colorBars(true, Intro.BACKGROUND);
    }

    private void colorBars(boolean dark, int color) {
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = new WeakReference<>(this);
        refresh();
        askGithub();
    }

    // ---- the page ----

    private void build() {
        int theme = prefs.getInt(Config.KEY_THEME, 0);
        int language = prefs.getInt(Config.KEY_LANG, 0);
        boolean dark = isDark(theme);
        boolean settings = screen != null && screen.areSettingsShown();
        text = AppStrings.of(language);
        screen = new Screen(this, text, dark, refreshRate(), theme, language, AUTHOR, this);
        screen.showSettings(settings);
        showGithub();
        setContentView(screen.view());
        colorBars(dark, screen.background());
    }

    private boolean isDark(int theme) {
        return switch (theme) {
            case THEME_LIGHT -> false;
            case THEME_DARK -> true;
            default -> (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        };
    }

    /** The highest rate the display can do. It decides how much time there is for a frame. */
    private int refreshRate() {
        float highest = 60;
        for (Display.Mode mode : getWindowManager().getDefaultDisplay().getSupportedModes()) {
            highest = Math.max(highest, mode.getRefreshRate());
        }
        return Math.round(highest);
    }

    @Override
    public void choose(String key, int position) {
        prefs.edit().putInt(key, position).apply();
        build();
        refresh();
    }

    @Override
    public void open(String address) {
        start(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
    }

    private void start(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    /** Asked every time the page is shown, so a new picture or a new release on GitHub appears here too. */
    private void askGithub() {
        GithubProfile.load(AUTHOR, answer -> runOnUiThread(() -> {
            profile = answer;
            showGithub();
        }));
        Release.load(answer -> runOnUiThread(() -> {
            release = answer;
            showGithub();
        }));
    }

    private void showGithub() {
        if (profile != null) {
            screen.showProfile(profile.name().isEmpty() ? "" : profile.name() + " (@" + AUTHOR + ")", profile.bio(),
                    profile.picture());
        }
        if (release != null && release.isNewerThan(Screen.version(this))) {
            screen.showUpdate(release.version());
        }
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
        boolean answered = reply != null && reply.getInt(Config.REPLY_VERSION) == Config.VERSION;
        if (service != null && !isInScope()) {
            screen.showStatus(Screen.Mood.ATTENTION, text.noScope, text.noScopeText, text.noScopeButton,
                    this::askForScope);
        } else if (answered) {
            screen.showParts(reply.getIntArray(Config.REPLY_STATES),
                    reply.getBoolean(Config.REPLY_THERMAL_KILLER));
        } else if (service != null) {
            screen.showStatus(Screen.Mood.ATTENTION, text.restart, text.restartText, null, null);
        } else if (SystemClock.uptimeMillis() - openedAt < CONNECT_MS) {
            screen.showStatus(Screen.Mood.WAITING, text.checking, null, null, null);
            screen.view().postDelayed(this::refresh, CONNECT_MS);
        } else {
            screen.showStatus(Screen.Mood.ATTENTION, text.noModule, text.noModuleText, null, null);
        }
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

    @Override
    public void restartLauncher() {
        ask(Config.RESTART_LAUNCHER, reply -> {
            if (reply != null) {
                Toast.makeText(this, text.launcherDone, Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, text.launcherByHand, Toast.LENGTH_LONG).show();
            start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + Config.LAUNCHER)));
        });
    }
}
