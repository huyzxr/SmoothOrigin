package com.huyzxr.smoothorigin;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

public class MainActivity extends Activity {
    private static final String GITHUB_USER = "huyzxr";
    private static final String GITHUB_PROFILE_URL = "https://github.com/huyzxr";
    private static final String GITHUB_REPO_URL = "https://github.com/huyzxr/SmoothOrigin";
    private static final String GITHUB_RELEASES_URL = "https://github.com/huyzxr/SmoothOrigin/releases/latest";

    private static volatile XposedService sXposedService = null;
    private static volatile boolean sServiceListenerRegistered = false;
    private static volatile WeakReference<MainActivity> sActiveActivity = new WeakReference<>(null);

    private final SmoothOriginConfig mConfig = new SmoothOriginConfig();
    private SharedPreferences mLocalPrefs;
    private SharedPreferences mRemotePrefs;
    private AppStrings mStr;
    private boolean mDark;
    private boolean mUpdatingUi = false;

    private Switch mMasterSwitch;
    private Switch mKeepStockSwitch;
    private Switch mBurstGuardSwitch;
    private Switch mVperfSwitch;
    private Switch mLowLatSwitch;
    private SeekBar mSpeedBar;
    private SeekBar mBounceBar;
    private SeekBar mZoomBar;
    private Switch mFastSettleSwitch;
    private Switch mSoftOpenSwitch;
    private Switch mDebugSwitch;

    private TextView mSpeedValue;
    private TextView mBounceValue;
    private TextView mZoomValue;
    private TextView mStatOpen;
    private TextView mStatClose;
    private TextView mStatZoom;
    private TextView mStatMode;

    private ImageView mAvatarView;
    private TextView mAuthorNameView;
    private TextView mAuthorBioView;

    // Color palette (clean minimal flat Light / Dark)
    private int mBgColor;
    private int mCardColor;
    private int mSurfaceColor;
    private int mBorderColor;
    private int mTextPrimary;
    private int mTextSecondary;
    private int mAccent;
    private int mDividerColor;

    public static boolean isModuleActive() {
        return sXposedService != null;
    }

    private static synchronized void ensureXposedServiceListener() {
        if (sServiceListenerRegistered) return;
        sServiceListenerRegistered = true;
        try {
            XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
                @Override
                public void onServiceBind(XposedService service) {
                    sXposedService = service;
                    MainActivity act = sActiveActivity.get();
                    if (act != null && !act.isFinishing()) {
                        act.runOnUiThread(() -> act.onXposedServiceConnected(service));
                    }
                }

                @Override
                public void onServiceDied(XposedService service) {
                    if (sXposedService == service) {
                        sXposedService = null;
                    }
                    MainActivity act = sActiveActivity.get();
                    if (act != null && !act.isFinishing()) {
                        act.runOnUiThread(act::onXposedServiceDisconnected);
                    }
                }
            });
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        sActiveActivity = new WeakReference<>(this);
        ensureXposedServiceListener();

        mLocalPrefs = getSharedPreferences(SmoothOriginConfig.PREFS_NAME, Context.MODE_PRIVATE);
        mConfig.loadFromPrefs(mLocalPrefs);

        if (sXposedService != null) {
            attachRemotePrefs(sXposedService);
        }
        buildUi();
    }

    private void attachRemotePrefs(XposedService service) {
        try {
            SharedPreferences rp = service.getRemotePreferences(SmoothOriginConfig.PREFS_NAME);
            mRemotePrefs = rp;
            if (rp.getAll().isEmpty()) {
                // First-time migration from local prefs to modern libxposed RemotePreferences
                mConfig.saveToPrefs(rp);
            } else {
                mConfig.loadFromPrefs(rp);
                mConfig.saveToPrefs(mLocalPrefs);
            }
        } catch (Throwable ignored) {
            mRemotePrefs = null;
        }
    }

    private void onXposedServiceConnected(XposedService service) {
        attachRemotePrefs(service);
        buildUi();
        loadRealtimeGithubProfile(GITHUB_USER);
    }

    private void onXposedServiceDisconnected() {
        mRemotePrefs = null;
        buildUi();
        loadRealtimeGithubProfile(GITHUB_USER);
    }

    @Override
    protected void onResume() {
        super.onResume();
        sActiveActivity = new WeakReference<>(this);
        // Refresh live GitHub avatar & profile on every open/resume (no stale cache)
        loadRealtimeGithubProfile(GITHUB_USER);
    }

    private boolean resolveDarkTheme() {
        if (mConfig.uiTheme == SmoothOriginConfig.THEME_DARK) return true;
        if (mConfig.uiTheme == SmoothOriginConfig.THEME_LIGHT) return false;
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void buildUi() {
        mStr = AppStrings.resolve(mConfig.uiLang);
        mDark = resolveDarkTheme();

        mBgColor = mDark ? Color.parseColor("#0D0F14") : Color.parseColor("#F4F6F9");
        mCardColor = mDark ? Color.parseColor("#171A21") : Color.parseColor("#FFFFFF");
        mSurfaceColor = mDark ? Color.parseColor("#212530") : Color.parseColor("#EDF1F7");
        mBorderColor = mDark ? Color.parseColor("#272C38") : Color.parseColor("#E2E8F0");
        mTextPrimary = mDark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        mTextSecondary = mDark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        mAccent = mDark ? Color.parseColor("#38BDF8") : Color.parseColor("#0284C7");
        mDividerColor = mDark ? Color.parseColor("#242936") : Color.parseColor("#E8EDF4");

        Window window = getWindow();
        window.setStatusBarColor(mBgColor);
        window.setNavigationBarColor(mBgColor);
        int sysFlags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (!mDark) {
            sysFlags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(sysFlags);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(mBgColor);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);

        // Edge-to-Edge safe insets on Android 15/16
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(24));
        scroll.addView(root);

        // === Header ===
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout headerCol = new LinearLayout(this);
        headerCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("SmoothOrigin");
        title.setTextColor(mTextPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerCol.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(mStr.subtitle);
        subtitle.setTextColor(mTextSecondary);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setPadding(0, dp(2), dp(8), 0);
        headerCol.addView(subtitle);
        headerRow.addView(headerCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView verPill = new TextView(this);
        verPill.setText("v2.2.0");
        verPill.setTextColor(mAccent);
        verPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        verPill.setTypeface(Typeface.DEFAULT_BOLD);
        verPill.setPadding(dp(10), dp(5), dp(10), dp(5));
        verPill.setBackground(makeRoundedRect(mSurfaceColor, mBorderColor, dp(12)));
        headerRow.addView(verPill);

        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(14);
        root.addView(headerRow, hLp);

        // === Status Banner ===
        boolean active = isModuleActive();
        TextView statusBanner = new TextView(this);
        String activeText = mStr.statusActive;
        if (active && sXposedService != null) {
            try {
                activeText = mStr.statusActive + " (API " + sXposedService.getApiVersion() + ")";
            } catch (Throwable ignored) {}
        }
        statusBanner.setText(active ? activeText : mStr.statusInactive);
        statusBanner.setTextColor(active
                ? (mDark ? Color.parseColor("#34D399") : Color.parseColor("#047857"))
                : (mDark ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309")));
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusBanner.setPadding(dp(14), dp(11), dp(14), dp(11));
        statusBanner.setBackground(makeRoundedRect(
                active ? (mDark ? Color.parseColor("#11281E") : Color.parseColor("#ECFDF5"))
                       : (mDark ? Color.parseColor("#2B210E") : Color.parseColor("#FFFBEB")),
                active ? (mDark ? Color.parseColor("#1B4332") : Color.parseColor("#A7F3D0"))
                       : (mDark ? Color.parseColor("#4D3913") : Color.parseColor("#FDE68A")),
                dp(14)));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = dp(12);
        root.addView(statusBanner, bLp);

        // === Card 1: Master Switch ===
        LinearLayout cardMaster = makeCard();
        LinearLayout masterRow = new LinearLayout(this);
        masterRow.setOrientation(LinearLayout.HORIZONTAL);
        masterRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout masterCol = new LinearLayout(this);
        masterCol.setOrientation(LinearLayout.VERTICAL);
        TextView masterTitle = new TextView(this);
        masterTitle.setText(mStr.masterTitle);
        masterTitle.setTextColor(mTextPrimary);
        masterTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        masterTitle.setTypeface(Typeface.DEFAULT_BOLD);
        TextView masterDesc = new TextView(this);
        masterDesc.setText(mStr.masterDesc);
        masterDesc.setTextColor(mTextSecondary);
        masterDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        masterDesc.setPadding(0, dp(2), dp(8), 0);
        masterCol.addView(masterTitle);
        masterCol.addView(masterDesc);
        masterRow.addView(masterCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        mMasterSwitch = new Switch(this);
        masterRow.addView(mMasterSwitch);
        cardMaster.addView(masterRow);
        root.addView(cardMaster);

        // === Card 2: Appearance (Light/Dark) & Language (VI/EN/ZH/RU) ===
        LinearLayout cardLook = makeCard();
        cardLook.addView(makeSectionTitle(mStr.secAppearance));

        TextView themeLbl = new TextView(this);
        themeLbl.setText(mStr.themeLabel);
        themeLbl.setTextColor(mTextPrimary);
        themeLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        themeLbl.setPadding(0, 0, 0, dp(8));
        cardLook.addView(themeLbl);

        addSegmentedRow(
                cardLook,
                new String[]{mStr.themeAuto, mStr.themeLight, mStr.themeDark},
                mConfig.uiTheme,
                idx -> {
                    if (mConfig.uiTheme == idx) return;
                    mConfig.uiTheme = idx;
                    saveAllPrefs();
                    buildUi();
                    loadRealtimeGithubProfile(GITHUB_USER);
                });

        addDivider(cardLook);

        TextView langLbl = new TextView(this);
        langLbl.setText(mStr.langLabel);
        langLbl.setTextColor(mTextPrimary);
        langLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        langLbl.setPadding(0, dp(4), 0, dp(8));
        cardLook.addView(langLbl);

        addSegmentedRow(
                cardLook,
                new String[]{mStr.langAuto, "VI", "EN", "中文", "RU"},
                mConfig.uiLang,
                idx -> {
                    if (mConfig.uiLang == idx) return;
                    mConfig.uiLang = idx;
                    saveAllPrefs();
                    buildUi();
                    loadRealtimeGithubProfile(GITHUB_USER);
                });
        root.addView(cardLook);

        // === Card 3: Stock-Preserving 120Hz Smoothness Engine ===
        LinearLayout cardSmooth = makeCard();
        cardSmooth.addView(makeSectionTitle(mStr.secSmooth));

        mKeepStockSwitch = addSwitchRow(cardSmooth, mStr.keepStockTitle, mStr.keepStockDesc, false);
        addDivider(cardSmooth);
        mBurstGuardSwitch = addSwitchRow(cardSmooth, mStr.burstGuardTitle, mStr.burstGuardDesc, true);
        addDivider(cardSmooth);
        mVperfSwitch = addSwitchRow(cardSmooth, mStr.vperfTitle, mStr.vperfDesc, true);
        addDivider(cardSmooth);
        mLowLatSwitch = addSwitchRow(cardSmooth, mStr.lowLatTitle, mStr.lowLatDesc, true);
        root.addView(cardSmooth);

        // === Card 4 & 5: Optional Custom Spring & Blur Tuning (only shown when Keep Stock is OFF) ===
        mSpeedBar = null;
        mBounceBar = null;
        mZoomBar = null;
        mSpeedValue = null;
        mBounceValue = null;
        mZoomValue = null;
        mFastSettleSwitch = null;
        mSoftOpenSwitch = null;

        if (!mConfig.keepStockAnim) {
            LinearLayout cardTune = makeCard();
            cardTune.addView(makeSectionTitle(mStr.secMotion));

            mSpeedValue = new TextView(this);
            mSpeedBar = addSliderRow(cardTune, mStr.speedTitle, mStr.speedHint, mSpeedValue, 130);
            addDivider(cardTune);

            mBounceValue = new TextView(this);
            mBounceBar = addSliderRow(cardTune, mStr.bounceTitle, mStr.bounceHint, mBounceValue, 20);
            addDivider(cardTune);

            mZoomValue = new TextView(this);
            mZoomBar = addSliderRow(cardTune, mStr.zoomTitle, mStr.zoomHint, mZoomValue, 15);
            addDivider(cardTune);

            mFastSettleSwitch = addSwitchRow(cardTune, mStr.fastTitle, mStr.fastDesc, true);
            addDivider(cardTune);
            mSoftOpenSwitch = addSwitchRow(cardTune, mStr.softOpenTitle, mStr.softOpenDesc, true);
            root.addView(cardTune);

            LinearLayout cardBlur = makeCard();
            cardBlur.addView(makeSectionTitle(mStr.secBlur));
            addSegmentedRow(
                    cardBlur,
                    new String[]{mStr.blurOff, mStr.blurSubtle, mStr.blurStock},
                    mConfig.blurMode,
                    idx -> {
                        if (mUpdatingUi || mConfig.blurMode == idx) return;
                        mConfig.blurMode = idx;
                        saveAndBroadcast(false);
                        buildUi();
                        loadRealtimeGithubProfile(GITHUB_USER);
                    });
            TextView blurHint = new TextView(this);
            blurHint.setText(mStr.blurHint);
            blurHint.setTextColor(mTextSecondary);
            blurHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            blurHint.setPadding(dp(2), dp(8), dp(2), 0);
            cardBlur.addView(blurHint);
            root.addView(cardBlur);
        }

        // === Card 5: Live Telemetry + Debug ===
        LinearLayout cardInfo = makeCard();
        cardInfo.addView(makeSectionTitle(mStr.secTelemetry));

        LinearLayout statRow1 = new LinearLayout(this);
        statRow1.setOrientation(LinearLayout.HORIZONTAL);
        mStatOpen = addStatTile(statRow1, mStr.statOpen, true);
        mStatClose = addStatTile(statRow1, mStr.statClose, false);
        cardInfo.addView(statRow1);

        LinearLayout statRow2 = new LinearLayout(this);
        statRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sr2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sr2Lp.topMargin = dp(8);
        mStatZoom = addStatTile(statRow2, mStr.statHome, true);
        mStatMode = addStatTile(statRow2, mStr.statState, false);
        cardInfo.addView(statRow2, sr2Lp);

        addDivider(cardInfo);
        LinearLayout debugRow = new LinearLayout(this);
        debugRow.setOrientation(LinearLayout.HORIZONTAL);
        debugRow.setGravity(Gravity.CENTER_VERTICAL);
        debugRow.setPadding(0, dp(4), 0, 0);
        TextView debugLbl = new TextView(this);
        debugLbl.setText(mStr.debugLabel);
        debugLbl.setTextColor(mTextPrimary);
        debugLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        debugRow.addView(debugLbl, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mDebugSwitch = new Switch(this);
        debugRow.addView(mDebugSwitch);
        cardInfo.addView(debugRow);
        root.addView(cardInfo);

        // === Card 6: GitHub Author & Open Source (Real-time Avatar) ===
        LinearLayout cardAuthor = makeCard();
        cardAuthor.addView(makeSectionTitle(mStr.secAuthor));

        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        authorRow.setPadding(0, dp(2), 0, dp(8));
        authorRow.setOnClickListener(v -> openUrl(GITHUB_PROFILE_URL));

        mAvatarView = new ImageView(this);
        mAvatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mAvatarView.setImageBitmap(makeInitialAvatar(GITHUB_USER, 160));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        avLp.rightMargin = dp(12);
        authorRow.addView(mAvatarView, avLp);

        LinearLayout authorCol = new LinearLayout(this);
        authorCol.setOrientation(LinearLayout.VERTICAL);
        mAuthorNameView = new TextView(this);
        mAuthorNameView.setText("Huy (@" + GITHUB_USER + ")");
        mAuthorNameView.setTextColor(mTextPrimary);
        mAuthorNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        mAuthorNameView.setTypeface(Typeface.DEFAULT_BOLD);
        authorCol.addView(mAuthorNameView);

        mAuthorBioView = new TextView(this);
        mAuthorBioView.setText(mStr.authorDefaultBio);
        mAuthorBioView.setTextColor(mTextSecondary);
        mAuthorBioView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mAuthorBioView.setPadding(0, dp(2), 0, 0);
        authorCol.addView(mAuthorBioView);
        authorRow.addView(authorCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(this);
        arrow.setText("↗");
        arrow.setTextColor(mAccent);
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        arrow.setTypeface(Typeface.DEFAULT_BOLD);
        authorRow.addView(arrow);
        cardAuthor.addView(authorRow);

        addDivider(cardAuthor);

        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lrLp.topMargin = dp(8);

        TextView btnSource = makeChipButton(mStr.btnSource + " ↗");
        btnSource.setOnClickListener(v -> openUrl(GITHUB_REPO_URL));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sLp.rightMargin = dp(6);
        linkRow.addView(btnSource, sLp);

        TextView btnReleases = makeChipButton(mStr.btnReleases + " ↗");
        btnReleases.setOnClickListener(v -> openUrl(GITHUB_RELEASES_URL));
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rLp.leftMargin = dp(6);
        linkRow.addView(btnReleases, rLp);
        cardAuthor.addView(linkRow, lrLp);
        root.addView(cardAuthor);

        // === Bottom Action Buttons (Single-line, never clips!) ===
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(4);
        btnRowLp.bottomMargin = dp(8);

        TextView btnReset = new TextView(this);
        btnReset.setText(mStr.btnReset);
        btnReset.setSingleLine(true);
        btnReset.setGravity(Gravity.CENTER);
        btnReset.setTextColor(mTextPrimary);
        btnReset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        btnReset.setTypeface(Typeface.DEFAULT_BOLD);
        btnReset.setPadding(dp(12), dp(14), dp(12), dp(14));
        btnReset.setBackground(makeRoundedRect(mCardColor, mBorderColor, dp(16)));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        resetLp.rightMargin = dp(7);
        btnRow.addView(btnReset, resetLp);

        TextView btnApply = new TextView(this);
        btnApply.setText(mStr.btnApply);
        btnApply.setSingleLine(true);
        btnApply.setGravity(Gravity.CENTER);
        btnApply.setTextColor(Color.WHITE);
        btnApply.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        btnApply.setTypeface(Typeface.DEFAULT_BOLD);
        btnApply.setPadding(dp(12), dp(14), dp(12), dp(14));
        btnApply.setBackground(makeRoundedRect(Color.parseColor("#0284C7"), 0, dp(16)));
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        applyLp.leftMargin = dp(7);
        btnRow.addView(btnApply, applyLp);
        root.addView(btnRow, btnRowLp);

        // === Force-Stop & Restart Launcher Button (Root with App-Info fallback) ===
        TextView btnForceStop = new TextView(this);
        btnForceStop.setText(mStr.btnForceStop);
        btnForceStop.setSingleLine(true);
        btnForceStop.setGravity(Gravity.CENTER);
        btnForceStop.setTextColor(mDark ? Color.parseColor("#FCA5A5") : Color.parseColor("#DC2626"));
        btnForceStop.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        btnForceStop.setTypeface(Typeface.DEFAULT_BOLD);
        btnForceStop.setPadding(dp(12), dp(13), dp(12), dp(13));
        btnForceStop.setBackground(makeRoundedRect(
                mDark ? Color.parseColor("#241517") : Color.parseColor("#FEF2F2"),
                mDark ? Color.parseColor("#4C1D24") : Color.parseColor("#FECACA"),
                dp(16)));
        LinearLayout.LayoutParams fsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fsLp.topMargin = dp(2);
        fsLp.bottomMargin = dp(10);
        btnForceStop.setOnClickListener(v -> forceStopLauncher());
        root.addView(btnForceStop, fsLp);

        setContentView(scroll);
        syncUiFromConfig();
        bindListeners(btnReset, btnApply);
    }

    private void forceStopLauncher() {
        saveAllPrefs();
        Toast.makeText(this, mStr.toastRestarting, Toast.LENGTH_SHORT).show();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            boolean ok = false;
            try {
                // Ensure async RemotePreferences IPC commit finishes before restarting Launcher
                Thread.sleep(150);
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "am force-stop com.bbk.launcher2"});
                ok = (p.waitFor() == 0);
            } catch (Throwable ignored) {
            }
            final boolean success = ok;
            main.post(() -> {
                if (success) {
                    Toast.makeText(MainActivity.this, mStr.toastRestarted, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(MainActivity.this, mStr.toastFallbackSettings, Toast.LENGTH_LONG).show();
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        intent.setData(Uri.parse("package:com.bbk.launcher2"));
                        startActivity(intent);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }, "SmoothOrigin-ForceStop").start();
    }

    private interface OnTabClick {
        void onClick(int index);
    }

    private void addSegmentedRow(LinearLayout parent, String[] labels, int selectedIdx, final OnTabClick listener) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setPadding(dp(3), dp(3), dp(3), dp(3));
        container.setBackground(makeRoundedRect(mSurfaceColor, mBorderColor, dp(12)));

        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean active = (i == selectedIdx);
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setPadding(dp(6), dp(9), dp(6), dp(9));
            if (active) {
                tv.setBackground(makeRoundedRect(mCardColor, mBorderColor, dp(9)));
                tv.setTextColor(mAccent);
                tv.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                tv.setBackground(null);
                tv.setTextColor(mTextSecondary);
                tv.setTypeface(Typeface.DEFAULT);
            }
            tv.setOnClickListener(v -> listener.onClick(idx));
            container.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        parent.addView(container, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void syncUiFromConfig() {
        mUpdatingUi = true;
        mMasterSwitch.setChecked(mConfig.enabled);
        mKeepStockSwitch.setChecked(mConfig.keepStockAnim);
        mBurstGuardSwitch.setChecked(mConfig.burstGuard);
        mVperfSwitch.setChecked(mConfig.vperfBoost);
        mLowLatSwitch.setChecked(mConfig.lowLatency);
        if (mSpeedBar != null) mSpeedBar.setProgress(Math.round((mConfig.speedScale - 0.50f) * 100f));
        if (mBounceBar != null) mBounceBar.setProgress(Math.round((0.10f - mConfig.bounceOffset) * 100f));
        if (mZoomBar != null) mZoomBar.setProgress(Math.round((mConfig.wallpaperZoom - 1.00f) * 100f));
        if (mFastSettleSwitch != null) mFastSettleSwitch.setChecked(mConfig.fastSettle);
        if (mSoftOpenSwitch != null) mSoftOpenSwitch.setChecked(mConfig.softOpen);
        mDebugSwitch.setChecked(mConfig.debugLog);
        updateLabels();
        mUpdatingUi = false;
    }

    private void updateLabels() {
        if (mSpeedValue != null) {
            mSpeedValue.setText(String.format(Locale.US, "%.2fx", mConfig.speedScale));
        }
        if (mBounceValue != null) {
            int softness = Math.round(-mConfig.bounceOffset * 100f);
            if (softness == 0) {
                mBounceValue.setText(mStr.bounceDefault);
            } else if (softness > 0) {
                mBounceValue.setText(mStr.bounceSoft + softness);
            } else {
                mBounceValue.setText(mStr.bounceFirm + softness);
            }
        }
        if (mZoomValue != null) {
            mZoomValue.setText(String.format(Locale.US, "%.2fx", mConfig.wallpaperZoom));
        }

        if (mConfig.keepStockAnim) {
            mStatOpen.setText(mStr.statStock120);
            mStatClose.setText(mStr.statStock120);
            mStatZoom.setText(mStr.statStockHome);
            mStatMode.setText(mConfig.enabled ? mStr.stateOnStock : mStr.stateOff);
        } else {
            SmoothOriginConfig.Profile p = mConfig.getProfile();
            mStatOpen.setText(String.format(Locale.US, "d=%.2f · k=%.0f",
                    mConfig.adjustDamping(p.openDamping[0], false),
                    mConfig.adjustStiffness(p.openStiffness[0])));
            mStatClose.setText(String.format(Locale.US, "d=%.2f · k=%.0f",
                    mConfig.adjustDamping(p.closeDamping[0], false),
                    mConfig.adjustStiffness(p.closeStiffness[0])));
            mStatZoom.setText(String.format(Locale.US, "%.2fx · %.0f%%",
                    mConfig.wallpaperZoom, p.homeIconEndScale * 100f));
            mStatMode.setText(mConfig.enabled
                    ? (mConfig.fastSettle ? mStr.stateOnFast : mStr.stateOnStd)
                    : mStr.stateOff);
        }
    }

    private void saveAllPrefs() {
        mConfig.saveToPrefs(mLocalPrefs);
        if (mRemotePrefs != null) {
            try {
                mConfig.saveToPrefs(mRemotePrefs);
            } catch (Throwable ignored) {}
        }
    }

    private void saveAndBroadcast(boolean showToast) {
        saveAllPrefs();
        Intent intent = new Intent(SmoothOriginConfig.ACTION_RELOAD);
        intent.setPackage("com.bbk.launcher2");
        mConfig.writeToIntent(intent);
        sendBroadcast(intent);
        updateLabels();
        if (showToast) {
            Toast.makeText(this, mStr.toastApplied, Toast.LENGTH_SHORT).show();
        }
    }

    private void bindListeners(View btnReset, View btnApply) {
        mMasterSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.enabled = checked;
            saveAndBroadcast(false);
        });

        mKeepStockSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.keepStockAnim = checked;
            saveAndBroadcast(false);
            buildUi();
            loadRealtimeGithubProfile(GITHUB_USER);
        });

        mBurstGuardSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.burstGuard = checked;
            saveAndBroadcast(false);
        });

        mVperfSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.vperfBoost = checked;
            saveAndBroadcast(false);
        });

        mLowLatSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.lowLatency = checked;
            saveAndBroadcast(false);
        });

        if (mFastSettleSwitch != null) {
            mFastSettleSwitch.setOnCheckedChangeListener((v, checked) -> {
                if (mUpdatingUi) return;
                mConfig.fastSettle = checked;
                saveAndBroadcast(false);
            });
        }

        if (mSoftOpenSwitch != null) {
            mSoftOpenSwitch.setOnCheckedChangeListener((v, checked) -> {
                if (mUpdatingUi) return;
                mConfig.softOpen = checked;
                saveAndBroadcast(false);
            });
        }

        mDebugSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.debugLog = checked;
            saveAndBroadcast(false);
        });

        SeekBar.OnSeekBarChangeListener seekListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (mUpdatingUi || !fromUser) return;
                if (seekBar == mSpeedBar) {
                    mConfig.speedScale = 0.50f + progress / 100f;
                } else if (seekBar == mBounceBar) {
                    mConfig.bounceOffset = 0.10f - progress / 100f;
                } else if (seekBar == mZoomBar) {
                    mConfig.wallpaperZoom = 1.00f + progress / 100f;
                }
                updateLabels();
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveAndBroadcast(false);
            }
        };
        if (mSpeedBar != null) mSpeedBar.setOnSeekBarChangeListener(seekListener);
        if (mBounceBar != null) mBounceBar.setOnSeekBarChangeListener(seekListener);
        if (mZoomBar != null) mZoomBar.setOnSeekBarChangeListener(seekListener);

        btnReset.setOnClickListener(v -> {
            mConfig.resetDefaults();
            saveAndBroadcast(true);
            buildUi();
            loadRealtimeGithubProfile(GITHUB_USER);
        });

        btnApply.setOnClickListener(v -> saveAndBroadcast(true));
    }

    /**
     * Fetches live GitHub avatar & profile on every resume without stale HTTP cache.
     */
    private void loadRealtimeGithubProfile(final String username) {
        final Handler main = new Handler(Looper.getMainLooper());
        final ImageView targetAvatar = mAvatarView;
        final TextView targetName = mAuthorNameView;
        final TextView targetBio = mAuthorBioView;
        if (targetAvatar == null) return;

        new Thread(() -> {
            String avatarUrl = null;
            String displayName = null;
            String bio = null;
            long bust = System.currentTimeMillis();

            HttpURLConnection conn = null;
            try {
                URL apiUrl = new URL("https://api.github.com/users/" + username);
                conn = (HttpURLConnection) apiUrl.openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setUseCaches(false);
                conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
                conn.setRequestProperty("Pragma", "no-cache");
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "SmoothOrigin-Android");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();
                    JSONObject obj = new JSONObject(sb.toString());
                    avatarUrl = obj.optString("avatar_url", null);
                    String n = obj.optString("name", "");
                    if (n != null && !n.trim().isEmpty() && !"null".equals(n)) displayName = n.trim();
                    String b = obj.optString("bio", "");
                    if (b != null && !b.trim().isEmpty() && !"null".equals(b)) bio = b.trim();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }

            if (avatarUrl == null || avatarUrl.isEmpty()) {
                avatarUrl = "https://github.com/" + username + ".png?size=240&t=" + bust;
            } else {
                avatarUrl = avatarUrl + (avatarUrl.contains("?") ? "&" : "?") + "s=240&t=" + bust;
            }

            Bitmap circleBmp = null;
            HttpURLConnection imgConn = null;
            try {
                URL u = new URL(avatarUrl);
                imgConn = (HttpURLConnection) u.openConnection();
                imgConn.setInstanceFollowRedirects(true);
                imgConn.setConnectTimeout(7000);
                imgConn.setReadTimeout(7000);
                imgConn.setUseCaches(false);
                imgConn.setRequestProperty("Cache-Control", "no-cache, no-store");
                imgConn.setRequestProperty("User-Agent", "SmoothOrigin-Android");
                if (imgConn.getResponseCode() == 200) {
                    InputStream is = imgConn.getInputStream();
                    Bitmap raw = BitmapFactory.decodeStream(is);
                    is.close();
                    if (raw != null) {
                        circleBmp = makeCircularBitmap(raw, 180);
                        raw.recycle();
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (imgConn != null) imgConn.disconnect();
            }

            final Bitmap finalBmp = circleBmp;
            final String finalName = displayName;
            final String finalBio = bio;
            main.post(() -> {
                if (finalBmp != null && targetAvatar == mAvatarView) {
                    targetAvatar.setImageBitmap(finalBmp);
                }
                if (finalName != null && targetName == mAuthorNameView) {
                    targetName.setText(finalName + " (@" + username + ")");
                }
                if (finalBio != null && targetBio == mAuthorBioView) {
                    targetBio.setText(finalBio);
                }
            });
        }, "SmoothOrigin-Avatar").start();
    }

    private Bitmap makeInitialAvatar(String username, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.parseColor("#0284C7"));
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, p);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size * 0.42f);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        String ch = (username != null && !username.isEmpty()) ? username.substring(0, 1).toUpperCase() : "H";
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(ch, size * 0.5f, size * 0.5f - (fm.ascent + fm.descent) * 0.5f, p);
        return out;
    }

    private static Bitmap makeCircularBitmap(Bitmap src, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float r = size * 0.48f;
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        float scale = (r * 2f) / Math.min(src.getWidth(), src.getHeight());
        m.setScale(scale, scale);
        m.postTranslate((size - src.getWidth() * scale) * 0.5f, (size - src.getHeight() * scale) * 0.5f);
        shader.setLocalMatrix(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(shader);
        c.drawCircle(size * 0.5f, size * 0.5f, r, p);
        return out;
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Toast.makeText(this, url, Toast.LENGTH_SHORT).show();
        }
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(makeRoundedRect(mCardColor, mBorderColor, dp(18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(mAccent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.05f);
        tv.setPadding(0, 0, 0, dp(10));
        return tv;
    }

    private TextView addStatTile(LinearLayout row, String label, boolean rightGap) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(11), dp(9), dp(11), dp(9));
        tile.setBackground(makeRoundedRect(mSurfaceColor, 0, dp(12)));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(mTextSecondary);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(lbl);

        TextView val = new TextView(this);
        val.setTextColor(mTextPrimary);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        val.setSingleLine(true);
        val.setPadding(0, dp(3), 0, 0);
        tile.addView(val);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (rightGap) lp.rightMargin = dp(8);
        row.addView(tile, lp);
        return val;
    }

    private TextView makeChipButton(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(mTextPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setPadding(dp(10), dp(10), dp(10), dp(10));
        tv.setBackground(makeRoundedRect(mSurfaceColor, mBorderColor, dp(12)));
        return tv;
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String desc, boolean topPad) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (topPad) row.setPadding(0, dp(4), 0, 0);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(mTextPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        col.addView(tvTitle);

        TextView tvDesc = new TextView(this);
        tvDesc.setText(desc);
        tvDesc.setTextColor(mTextSecondary);
        tvDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvDesc.setPadding(0, dp(2), dp(8), 0);
        col.addView(tvDesc);

        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private SeekBar addSliderRow(LinearLayout parent, String title, String hint, TextView valueView, int max) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(0, dp(4), 0, dp(2));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(mTextPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        top.addView(tvTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        valueView.setTextColor(mAccent);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(valueView);
        parent.addView(top);

        TextView tvHint = new TextView(this);
        tvHint.setText(hint);
        tvHint.setTextColor(mTextSecondary);
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvHint.setPadding(0, 0, 0, dp(4));
        parent.addView(tvHint);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setPadding(dp(8), dp(4), dp(8), dp(8));
        parent.addView(sb);
        return sb;
    }

    private void addDivider(LinearLayout parent) {
        View v = new View(this);
        v.setBackgroundColor(mDividerColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        parent.addView(v, lp);
    }

    private GradientDrawable makeRoundedRect(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(radiusPx);
        if (strokeColor != 0) {
            d.setStroke(dp(1), strokeColor);
        }
        return d;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
