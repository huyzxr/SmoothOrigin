package com.huyzxr.smoothorigin;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String GITHUB_USER = "huyzxr";
    private static final String GITHUB_PROFILE_URL = "https://github.com/huyzxr";
    private static final String GITHUB_REPO_URL = "https://github.com/huyzxr/SmoothOrigin";
    private static final String GITHUB_RELEASES_URL = "https://github.com/huyzxr/SmoothOrigin/releases/latest";

    private final SmoothOriginConfig mConfig = new SmoothOriginConfig();
    private SharedPreferences mPrefs;

    private LiquidGlassUi.IosGlassSwitch mMasterSwitch;
    private LiquidGlassUi.IosSegmentedControl mBlurSegment;
    private SeekBar mSpeedBar;
    private SeekBar mBounceBar;
    private SeekBar mZoomBar;
    private LiquidGlassUi.IosGlassSwitch mFastSettleSwitch;
    private LiquidGlassUi.IosGlassSwitch mDebugSwitch;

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
    private boolean mDark;
    private boolean mUpdatingUi = false;

    // Hooked by SmoothOriginHook to return true when active in LSPosed
    public static boolean isModuleActive() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        mPrefs = openModulePrefs();
        mConfig.loadFromPrefs(mPrefs);

        mDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        int textPrimary = mDark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int textSecondary = mDark ? Color.parseColor("#B0C4DE") : Color.parseColor("#475569");
        int accent = mDark ? Color.parseColor("#38BDF8") : Color.parseColor("#0284C7");
        int dividerColor = mDark ? 0x20FFFFFF : 0x1A0F172A;

        // Clean edge-to-edge transparent system bars
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!mDark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);

        // Ambient mesh gradient backdrop container
        FrameLayout outer = new FrameLayout(this);
        outer.setBackground(new LiquidGlassUi.AmbientMeshDrawable(mDark));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        outer.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root);

        // Proper Android 15/16 Edge-to-Edge WindowInsets so header never overlaps status bar
        // and bottom buttons never clip under the gesture bar
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        // === iOS Large Navigation Header ===
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("SmoothOrigin");
        title.setTextColor(textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerText.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("OriginOS 6 · 120Hz Liquid Motion");
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        subtitle.setPadding(0, dp(2), 0, 0);
        headerText.addView(subtitle);
        headerRow.addView(headerText, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Floating glass version badge
        TextView verBadge = new TextView(this);
        verBadge.setText("v1.1.0");
        verBadge.setTextColor(accent);
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        verBadge.setTypeface(Typeface.DEFAULT_BOLD);
        verBadge.setPadding(dp(12), dp(6), dp(12), dp(6));
        verBadge.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 14, mDark, 0, false));
        headerRow.addView(verBadge);

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headerLp.bottomMargin = dp(16);
        root.addView(headerRow, headerLp);

        // === Status Glass Pill ===
        boolean active = isModuleActive();
        TextView statusBanner = new TextView(this);
        statusBanner.setText(active
                ? "● LSPosed đang hoạt động · Áp dụng tức thì 120Hz"
                : "○ Chưa kích hoạt trong LSPosed · Bật SmoothOrigin & tích com.bbk.launcher2");
        statusBanner.setTextColor(active ? Color.parseColor("#34D399") : Color.parseColor("#FBBF24"));
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusBanner.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        statusBanner.setPadding(dp(16), dp(12), dp(16), dp(12));
        statusBanner.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 20, mDark,
                active ? (mDark ? 0x2610B981 : 0xCCECFDF5) : (mDark ? 0x28F59E0B : 0xCCFFFBEB), false));
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bannerLp.bottomMargin = dp(14);
        root.addView(statusBanner, bannerLp);

        // === Card 1: Master Switch (Liquid Glass) ===
        LinearLayout cardMaster = makeGlassCard();
        LinearLayout masterRow = new LinearLayout(this);
        masterRow.setOrientation(LinearLayout.HORIZONTAL);
        masterRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout masterTextCol = new LinearLayout(this);
        masterTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView masterTitle = new TextView(this);
        masterTitle.setText("Tối ưu mượt 120Hz");
        masterTitle.setTextColor(textPrimary);
        masterTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        masterTitle.setTypeface(Typeface.DEFAULT_BOLD);
        TextView masterDesc = new TextView(this);
        masterDesc.setText("Đóng mở & chuyển app trơn tru, phản hồi chạm tức thì");
        masterDesc.setTextColor(textSecondary);
        masterDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        masterDesc.setPadding(0, dp(2), dp(10), 0);
        masterTextCol.addView(masterTitle);
        masterTextCol.addView(masterDesc);
        masterRow.addView(masterTextCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        mMasterSwitch = new LiquidGlassUi.IosGlassSwitch(this, mDark);
        masterRow.addView(mMasterSwitch);
        cardMaster.addView(masterRow);
        root.addView(cardMaster);

        // === Card 2: Physics Controls (Liquid Glass Sliders + Toggle) ===
        LinearLayout cardTune = makeGlassCard();
        cardTune.addView(makeSectionTitle("TINH CHỈNH CHUYỂN ĐỘNG", accent));

        mSpeedValue = new TextView(this);
        mSpeedBar = addSliderRow(cardTune, "Tốc độ hiệu ứng", "Chậm êm ← → Nhanh nhạy",
                mSpeedValue, 130, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        mBounceValue = new TextView(this);
        mBounceBar = addSliderRow(cardTune, "Độ êm lò xo", "Đằm chắc ← → Mềm nhẹ",
                mBounceValue, 20, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        mZoomValue = new TextView(this);
        mZoomBar = addSliderRow(cardTune, "Thu phóng hình nền", "1.00x (Tắt) → 1.15x",
                mZoomValue, 15, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        LinearLayout fastRow = new LinearLayout(this);
        fastRow.setOrientation(LinearLayout.HORIZONTAL);
        fastRow.setGravity(Gravity.CENTER_VERTICAL);
        fastRow.setPadding(0, dp(10), 0, dp(2));
        LinearLayout fastTextCol = new LinearLayout(this);
        fastTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView fastTitle = new TextView(this);
        fastTitle.setText("Chuyển app nhanh không khựng");
        fastTitle.setTextColor(textPrimary);
        fastTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        fastTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        TextView fastDesc = new TextView(this);
        fastDesc.setText("Cắt đuôi trễ dưới 1px & đồng bộ Quick Switch / Đa nhiệm");
        fastDesc.setTextColor(textSecondary);
        fastDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        fastDesc.setPadding(0, dp(2), dp(10), 0);
        fastTextCol.addView(fastTitle);
        fastTextCol.addView(fastDesc);
        fastRow.addView(fastTextCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mFastSettleSwitch = new LiquidGlassUi.IosGlassSwitch(this, mDark);
        fastRow.addView(mFastSettleSwitch);
        cardTune.addView(fastRow);
        root.addView(cardTune);

        // === Card 3: iOS Segmented Glass Picker for Window Blur ===
        LinearLayout cardBlur = makeGlassCard();
        cardBlur.addView(makeSectionTitle("HIỆU ỨNG MỜ KHI CHUYỂN APP", accent));
        mBlurSegment = new LiquidGlassUi.IosSegmentedControl(
                this,
                new String[]{"Tắt mờ", "Nhẹ & mượt", "Gốc hệ thống"},
                mDark);
        cardBlur.addView(mBlurSegment, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView blurHint = new TextView(this);
        blurHint.setText("Khuyên dùng “Nhẹ & mượt” hoặc “Tắt mờ” để đạt độ mượt tối đa 120Hz");
        blurHint.setTextColor(textSecondary);
        blurHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        blurHint.setPadding(dp(2), dp(10), dp(2), 0);
        cardBlur.addView(blurHint);
        root.addView(cardBlur);

        // === Card 4: Live Physics Glass Stat Grid + Debug Toggle ===
        LinearLayout cardInfo = makeGlassCard();
        cardInfo.addView(makeSectionTitle("THÔNG SỐ ĐANG CHẠY", accent));

        LinearLayout statRow1 = new LinearLayout(this);
        statRow1.setOrientation(LinearLayout.HORIZONTAL);
        mStatOpen = addStatTile(statRow1, "MỞ APP", textPrimary, textSecondary, true);
        mStatClose = addStatTile(statRow1, "ĐÓNG APP", textPrimary, textSecondary, false);
        cardInfo.addView(statRow1);

        LinearLayout statRow2 = new LinearLayout(this);
        statRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sr2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sr2Lp.topMargin = dp(8);
        mStatZoom = addStatTile(statRow2, "HÌNH NỀN & HOME", textPrimary, textSecondary, true);
        mStatMode = addStatTile(statRow2, "TRẠNG THÁI", textPrimary, textSecondary, false);
        cardInfo.addView(statRow2, sr2Lp);

        addDivider(cardInfo, dividerColor);
        LinearLayout debugRow = new LinearLayout(this);
        debugRow.setOrientation(LinearLayout.HORIZONTAL);
        debugRow.setGravity(Gravity.CENTER_VERTICAL);
        debugRow.setPadding(0, dp(8), 0, 0);
        TextView debugLabel = new TextView(this);
        debugLabel.setText("Ghi log debug vào LSPosed");
        debugLabel.setTextColor(textPrimary);
        debugLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        debugRow.addView(debugLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mDebugSwitch = new LiquidGlassUi.IosGlassSwitch(this, mDark);
        debugRow.addView(mDebugSwitch);
        cardInfo.addView(debugRow);
        root.addView(cardInfo);

        // === Card 5: GitHub Author & Open Source (Real-Time Avatar!) ===
        LinearLayout cardAuthor = makeGlassCard();
        cardAuthor.addView(makeSectionTitle("TÁC GIẢ & MÃ NGUỒN", accent));

        LinearLayout authorRow = new LinearLayout(this);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);
        authorRow.setPadding(0, dp(2), 0, dp(10));
        authorRow.setOnClickListener(v -> openUrl(GITHUB_PROFILE_URL));

        mAvatarView = new ImageView(this);
        mAvatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        avLp.rightMargin = dp(14);
        authorRow.addView(mAvatarView, avLp);

        LinearLayout authorInfoCol = new LinearLayout(this);
        authorInfoCol.setOrientation(LinearLayout.VERTICAL);

        mAuthorNameView = new TextView(this);
        mAuthorNameView.setText("Huy (@" + GITHUB_USER + ")");
        mAuthorNameView.setTextColor(textPrimary);
        mAuthorNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        mAuthorNameView.setTypeface(Typeface.DEFAULT_BOLD);
        authorInfoCol.addView(mAuthorNameView);

        mAuthorBioView = new TextView(this);
        mAuthorBioView.setText("Nhà phát triển SmoothOrigin · GitHub");
        mAuthorBioView.setTextColor(textSecondary);
        mAuthorBioView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mAuthorBioView.setPadding(0, dp(2), 0, 0);
        authorInfoCol.addView(mAuthorBioView);

        authorRow.addView(authorInfoCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView ghArrow = new TextView(this);
        ghArrow.setText("↗");
        ghArrow.setTextColor(accent);
        ghArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        ghArrow.setTypeface(Typeface.DEFAULT_BOLD);
        ghArrow.setPadding(dp(8), 0, dp(2), 0);
        authorRow.addView(ghArrow);
        cardAuthor.addView(authorRow);

        addDivider(cardAuthor, dividerColor);

        // Source code & Releases pill links
        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams linkRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        linkRowLp.topMargin = dp(10);

        TextView btnSource = makeGlassChip("Mã nguồn GitHub", textPrimary, accent);
        btnSource.setOnClickListener(v -> openUrl(GITHUB_REPO_URL));
        LinearLayout.LayoutParams srcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        srcLp.rightMargin = dp(6);
        linkRow.addView(btnSource, srcLp);

        TextView btnReleases = makeGlassChip("Cập nhật mới nhất", textPrimary, accent);
        btnReleases.setOnClickListener(v -> openUrl(GITHUB_RELEASES_URL));
        LinearLayout.LayoutParams relLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        relLp.leftMargin = dp(6);
        linkRow.addView(btnReleases, relLp);

        cardAuthor.addView(linkRow, linkRowLp);
        root.addView(cardAuthor);

        // === Bottom Dual Liquid Glass Action Pills (Fixed: NEVER wraps or clips!) ===
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(6);
        btnRowLp.bottomMargin = dp(8);

        TextView btnReset = new TextView(this);
        btnReset.setText("Đặt mặc định");
        btnReset.setSingleLine(true);
        btnReset.setGravity(Gravity.CENTER);
        btnReset.setTextColor(textPrimary);
        btnReset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btnReset.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btnReset.setPadding(dp(14), dp(15), dp(14), dp(15));
        btnReset.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 26, mDark, 0, false));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        resetLp.rightMargin = dp(7);
        btnRow.addView(btnReset, resetLp);

        TextView btnApply = new TextView(this);
        btnApply.setText("Áp dụng ngay");
        btnApply.setSingleLine(true);
        btnApply.setGravity(Gravity.CENTER);
        btnApply.setTextColor(Color.WHITE);
        btnApply.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btnApply.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btnApply.setPadding(dp(14), dp(15), dp(14), dp(15));
        btnApply.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 26, mDark, 0, true));
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        applyLp.leftMargin = dp(7);
        btnRow.addView(btnApply, applyLp);

        root.addView(btnRow, btnRowLp);

        setContentView(outer);
        syncUiFromConfig();
        bindListeners(btnReset, btnApply);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh real-time GitHub avatar & profile every time user returns to the app
        LiquidGlassUi.loadRealtimeGithubProfile(
                GITHUB_USER, mAvatarView, mAuthorNameView, mAuthorBioView, mDark);
    }

    private void openUrl(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, url, Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private SharedPreferences openModulePrefs() {
        try {
            return getSharedPreferences(SmoothOriginConfig.PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            return getSharedPreferences(SmoothOriginConfig.PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    private void syncUiFromConfig() {
        mUpdatingUi = true;
        mMasterSwitch.setChecked(mConfig.enabled, false);
        mBlurSegment.setSelectedIndex(mConfig.blurMode, false);
        mSpeedBar.setProgress(Math.round((mConfig.speedScale - 0.50f) * 100f));
        mBounceBar.setProgress(Math.round((0.10f - mConfig.bounceOffset) * 100f));
        mZoomBar.setProgress(Math.round((mConfig.wallpaperZoom - 1.00f) * 100f));
        mFastSettleSwitch.setChecked(mConfig.fastSettle, false);
        mDebugSwitch.setChecked(mConfig.debugLog, false);
        updateLabels();
        mUpdatingUi = false;
    }

    private void updateLabels() {
        mSpeedValue.setText(String.format(Locale.US, "%.2fx", mConfig.speedScale));
        int softness = Math.round(-mConfig.bounceOffset * 100f);
        if (softness == 0) {
            mBounceValue.setText("Chuẩn");
        } else if (softness > 0) {
            mBounceValue.setText("Mềm +" + softness);
        } else {
            mBounceValue.setText("Chắc " + softness);
        }
        mZoomValue.setText(String.format(Locale.US, "%.2fx", mConfig.wallpaperZoom));

        SmoothOriginConfig.Profile p = mConfig.getProfile();
        mStatOpen.setText(String.format(Locale.US, "d=%.2f · k=%.0f",
                mConfig.adjustDamping(p.openDamping[0], false),
                mConfig.adjustStiffness(p.openStiffness[0])));
        mStatClose.setText(String.format(Locale.US, "d=%.2f · k=%.0f",
                mConfig.adjustDamping(p.closeDamping[0], false),
                mConfig.adjustStiffness(p.closeStiffness[0])));
        mStatZoom.setText(String.format(Locale.US, "%.2fx · Home %.0f%%",
                mConfig.wallpaperZoom, p.homeIconEndScale * 100f));
        mStatMode.setText(mConfig.enabled
                ? (mConfig.fastSettle ? "120Hz · Fast-Settle" : "120Hz · Chuẩn")
                : "Đang tắt");
    }

    private void saveAndBroadcast(boolean showToast) {
        mConfig.saveToPrefs(mPrefs);
        Intent intent = new Intent(SmoothOriginConfig.ACTION_RELOAD);
        intent.setPackage("com.bbk.launcher2");
        mConfig.writeToIntent(intent);
        sendBroadcast(intent);
        updateLabels();
        if (showToast) {
            Toast.makeText(this, "Đã áp dụng SmoothOrigin!", Toast.LENGTH_SHORT).show();
        }
    }

    private void bindListeners(View btnReset, View btnApply) {
        mMasterSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.enabled = checked;
            saveAndBroadcast(false);
        });

        mBlurSegment.setOnSegmentSelectedListener(index -> {
            if (mUpdatingUi) return;
            mConfig.blurMode = index;
            saveAndBroadcast(false);
        });

        mFastSettleSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.fastSettle = checked;
            saveAndBroadcast(false);
        });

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

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveAndBroadcast(false);
            }
        };
        mSpeedBar.setOnSeekBarChangeListener(seekListener);
        mBounceBar.setOnSeekBarChangeListener(seekListener);
        mZoomBar.setOnSeekBarChangeListener(seekListener);

        btnReset.setOnClickListener(v -> {
            mConfig.resetDefaults();
            syncUiFromConfig();
            saveAndBroadcast(true);
        });

        btnApply.setOnClickListener(v -> saveAndBroadcast(true));
    }

    private LinearLayout makeGlassCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 26, mDark, 0, false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeSectionTitle(String text, int accent) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(accent);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(0, 0, 0, dp(10));
        return tv;
    }

    private TextView addStatTile(LinearLayout row, String label, int textPrimary, int textSecondary, boolean addRightGap) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(12), dp(10), dp(12), dp(10));
        tile.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 16, mDark,
                mDark ? 0x16FFFFFF : 0x55FFFFFF, false));

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(textSecondary);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(lbl);

        TextView val = new TextView(this);
        val.setTextColor(textPrimary);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        val.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        val.setSingleLine(true);
        val.setPadding(0, dp(3), 0, 0);
        tile.addView(val);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (addRightGap) lp.rightMargin = dp(8);
        row.addView(tile, lp);
        return val;
    }

    private TextView makeGlassChip(String label, int textPrimary, int accent) {
        TextView tv = new TextView(this);
        tv.setText(label + " ↗");
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(dp(10), dp(11), dp(10), dp(11));
        tv.setBackground(new LiquidGlassUi.GlassSurfaceDrawable(this, 16, mDark,
                mDark ? 0x1EFFFFFF : 0x66FFFFFF, false));
        return tv;
    }

    private SeekBar addSliderRow(LinearLayout parent, String title, String hint,
                                 TextView valueView, int max, int textPrimary, int textSecondary, int accent) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setPadding(0, dp(6), 0, dp(2));

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(textPrimary);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        tvTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        top.addView(tvTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        valueView.setTextColor(accent);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(valueView);
        parent.addView(top);

        TextView tvHint = new TextView(this);
        tvHint.setText(hint);
        tvHint.setTextColor(textSecondary);
        tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvHint.setPadding(0, 0, 0, dp(6));
        parent.addView(tvHint);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        LiquidGlassUi.styleIosSlider(sb, this, mDark);
        sb.setPadding(dp(12), dp(6), dp(12), dp(10));
        parent.addView(sb);
        return sb;
    }

    private void addDivider(LinearLayout parent, int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(4);
        parent.addView(v, lp);
    }

    private int dp(int value) {
        return LiquidGlassUi.dp(this, value);
    }
}
