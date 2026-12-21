package com.huyzxr.smoothorigin;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private final SmoothOriginConfig mConfig = new SmoothOriginConfig();
    private SharedPreferences mPrefs;

    private Switch mMasterSwitch;
    private RadioGroup mBlurGroup;
    private SeekBar mSpeedBar;
    private SeekBar mBounceBar;
    private SeekBar mZoomBar;
    private Switch mFastSettleSwitch;
    private Switch mDebugSwitch;

    private TextView mSpeedValue;
    private TextView mBounceValue;
    private TextView mZoomValue;
    private TextView mTelemetryView;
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

        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        int bgColor = dark ? Color.parseColor("#000000") : Color.parseColor("#F5F7FA");
        int cardColor = dark ? Color.parseColor("#16181D") : Color.parseColor("#FFFFFF");
        int textPrimary = dark ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int textSecondary = dark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B");
        int accent = Color.parseColor("#0EA5E9");
        int dividerColor = dark ? Color.parseColor("#262A33") : Color.parseColor("#E2E8F0");

        Window window = getWindow();
        window.setStatusBarColor(bgColor);
        window.setNavigationBarColor(bgColor);
        if (!dark) {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bgColor);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("SmoothOrigin");
        title.setTextColor(textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Tối ưu đóng mở & chuyển đổi ứng dụng mượt mà 120Hz cho OriginOS 6");
        subtitle.setTextColor(textSecondary);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Status pill
        boolean active = isModuleActive();
        TextView statusBanner = new TextView(this);
        statusBanner.setText(active
                ? "● LSPosed đang hoạt động — Áp dụng tức thì không cần khởi động lại"
                : "○ Chưa kích hoạt trong LSPosed — Hãy bật SmoothOrigin và tích chọn Trình khởi chạy hệ thống (com.bbk.launcher2)");
        statusBanner.setTextColor(active ? Color.parseColor("#12B76A") : Color.parseColor("#F79009"));
        statusBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusBanner.setPadding(dp(16), dp(12), dp(16), dp(12));
        statusBanner.setBackground(makeRoundedBg(
                active ? (dark ? Color.parseColor("#0D261A") : Color.parseColor("#ECFDF3"))
                       : (dark ? Color.parseColor("#2B1E0B") : Color.parseColor("#FFFAEB")),
                dp(18)
        ));
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bannerLp.bottomMargin = dp(14);
        root.addView(statusBanner, bannerLp);

        // Card 1: Master switch
        LinearLayout cardMaster = makeCard(cardColor);
        LinearLayout masterRow = new LinearLayout(this);
        masterRow.setOrientation(LinearLayout.HORIZONTAL);
        masterRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout masterTextCol = new LinearLayout(this);
        masterTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView masterTitle = new TextView(this);
        masterTitle.setText("Bật tối ưu mượt 120Hz");
        masterTitle.setTextColor(textPrimary);
        masterTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        masterTitle.setTypeface(Typeface.DEFAULT_BOLD);
        TextView masterDesc = new TextView(this);
        masterDesc.setText("Đóng mở & chuyển app trơn tru, phản hồi tức thì, không khựng");
        masterDesc.setTextColor(textSecondary);
        masterDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        masterTextCol.addView(masterTitle);
        masterTextCol.addView(masterDesc);
        masterRow.addView(masterTextCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        mMasterSwitch = new Switch(this);
        masterRow.addView(mMasterSwitch);
        cardMaster.addView(masterRow);
        root.addView(cardMaster);

        // Card 2: Fine-tuning sliders
        LinearLayout cardTune = makeCard(cardColor);
        cardTune.addView(makeSectionTitle("TINH CHỈNH CHUYỂN ĐỘNG", accent));

        // Speed slider (0.50 .. 1.80 -> 0..130)
        mSpeedValue = new TextView(this);
        mSpeedBar = addSliderRow(cardTune, "Tốc độ chuyển động", "Chậm êm ← → Nhanh nhạy",
                mSpeedValue, 130, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        // Bounce / damping offset (-0.10 .. +0.10 -> 0..20, inverted so right = softer)
        mBounceValue = new TextView(this);
        mBounceBar = addSliderRow(cardTune, "Độ êm lò xo", "Đằm chắc ← → Mềm nhẹ",
                mBounceValue, 20, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        // Wallpaper zoom (1.00 .. 1.15 -> 0..15)
        mZoomValue = new TextView(this);
        mZoomBar = addSliderRow(cardTune, "Thu phóng hình nền", "1.00x (Tắt) → 1.15x",
                mZoomValue, 15, textPrimary, textSecondary, accent);
        addDivider(cardTune, dividerColor);

        // Fast-Settle switch
        LinearLayout fastRow = new LinearLayout(this);
        fastRow.setOrientation(LinearLayout.HORIZONTAL);
        fastRow.setGravity(Gravity.CENTER_VERTICAL);
        fastRow.setPadding(0, dp(8), 0, dp(2));
        LinearLayout fastTextCol = new LinearLayout(this);
        fastTextCol.setOrientation(LinearLayout.VERTICAL);
        TextView fastTitle = new TextView(this);
        fastTitle.setText("Chuyển app nhanh không khựng");
        fastTitle.setTextColor(textPrimary);
        fastTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        TextView fastDesc = new TextView(this);
        fastDesc.setText("Cắt đuôi trễ dưới 1px & đồng bộ Quick Switch / Đa nhiệm");
        fastDesc.setTextColor(textSecondary);
        fastDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        fastTextCol.addView(fastTitle);
        fastTextCol.addView(fastDesc);
        fastRow.addView(fastTextCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mFastSettleSwitch = new Switch(this);
        fastRow.addView(mFastSettleSwitch);
        cardTune.addView(fastRow);
        root.addView(cardTune);

        // Card 3: Window Blur style
        LinearLayout cardBlur = makeCard(cardColor);
        cardBlur.addView(makeSectionTitle("HIỆU ỨNG MỜ KHI CHUYỂN APP", accent));
        mBlurGroup = new RadioGroup(this);
        mBlurGroup.setOrientation(RadioGroup.VERTICAL);
        addSimpleRadio(mBlurGroup, SmoothOriginConfig.BLUR_SUBTLE, "Nhẹ & mượt (Khuyên dùng)", textPrimary);
        addSimpleRadio(mBlurGroup, SmoothOriginConfig.BLUR_OFF, "Tắt mờ hoàn toàn (Tối ưu mượt tối đa)", textPrimary);
        addSimpleRadio(mBlurGroup, SmoothOriginConfig.BLUR_STOCK, "Giữ nguyên độ mờ gốc hệ thống", textPrimary);
        cardBlur.addView(mBlurGroup);
        root.addView(cardBlur);

        // Card 4: Live physics readout + Debug switch
        LinearLayout cardInfo = makeCard(cardColor);
        cardInfo.addView(makeSectionTitle("THÔNG SỐ ĐANG CHẠY", accent));
        mTelemetryView = new TextView(this);
        mTelemetryView.setTextColor(textSecondary);
        mTelemetryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mTelemetryView.setTypeface(Typeface.MONOSPACE);
        mTelemetryView.setLineSpacing(dp(3), 1f);
        cardInfo.addView(mTelemetryView);

        addDivider(cardInfo, dividerColor);
        LinearLayout debugRow = new LinearLayout(this);
        debugRow.setOrientation(LinearLayout.HORIZONTAL);
        debugRow.setGravity(Gravity.CENTER_VERTICAL);
        debugRow.setPadding(0, dp(6), 0, 0);
        TextView debugLabel = new TextView(this);
        debugLabel.setText("Ghi log debug vào LSPosed");
        debugLabel.setTextColor(textPrimary);
        debugLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        debugRow.addView(debugLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mDebugSwitch = new Switch(this);
        debugRow.addView(mDebugSwitch);
        cardInfo.addView(debugRow);
        root.addView(cardInfo);

        // Action Buttons
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(4);

        Button btnReset = new Button(this);
        btnReset.setText("Khôi phục mặc định");
        btnReset.setAllCaps(false);
        btnReset.setTextColor(textPrimary);
        btnReset.setBackground(makeRoundedBg(cardColor, dp(22)));
        LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        resetLp.rightMargin = dp(8);
        btnRow.addView(btnReset, resetLp);

        Button btnApply = new Button(this);
        btnApply.setText("Áp dụng ngay");
        btnApply.setAllCaps(false);
        btnApply.setTextColor(Color.WHITE);
        btnApply.setTypeface(Typeface.DEFAULT_BOLD);
        btnApply.setBackground(makeRoundedBg(accent, dp(22)));
        LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        applyLp.leftMargin = dp(8);
        btnRow.addView(btnApply, applyLp);
        root.addView(btnRow, btnRowLp);

        setContentView(scroll);
        syncUiFromConfig();
        bindListeners(btnReset, btnApply);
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
        mMasterSwitch.setChecked(mConfig.enabled);
        mBlurGroup.check(2000 + mConfig.blurMode);
        mSpeedBar.setProgress(Math.round((mConfig.speedScale - 0.50f) * 100f));
        mBounceBar.setProgress(Math.round((0.10f - mConfig.bounceOffset) * 100f));
        mZoomBar.setProgress(Math.round((mConfig.wallpaperZoom - 1.00f) * 100f));
        mFastSettleSwitch.setChecked(mConfig.fastSettle);
        mDebugSwitch.setChecked(mConfig.debugLog);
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
        mTelemetryView.setText(String.format(Locale.US,
                "Trạng thái: %s (SmoothOrigin 120Hz)\n"
                + "Mở app    : d=%.2f / k=%.0f  (w=%.0f, h=%.0f)\n"
                + "Đóng app  : dX=%.2f dY=%.2f / kX=%.0f kY=%.0f\n"
                + "Nền       : zoom %.2fx | Home %.0f%% | FastSettle %s",
                mConfig.enabled ? "Đang bật" : "Đang tắt",
                mConfig.adjustDamping(p.openDamping[0], false),
                mConfig.adjustStiffness(p.openStiffness[0]),
                mConfig.adjustStiffness(p.openStiffness[2]),
                mConfig.adjustStiffness(p.openStiffness[3]),
                mConfig.adjustDamping(p.closeDamping[0], false),
                mConfig.adjustDamping(p.closeDamping[1], false),
                mConfig.adjustStiffness(p.closeStiffness[0]),
                mConfig.adjustStiffness(p.closeStiffness[1]),
                mConfig.wallpaperZoom,
                p.homeIconEndScale * 100f,
                mConfig.fastSettle ? "Bật" : "Tắt"
        ));
    }

    private void saveAndBroadcast(boolean showToast) {
        mConfig.saveToPrefs(mPrefs);
        Intent intent = new Intent(SmoothOriginConfig.ACTION_RELOAD);
        intent.setPackage("com.bbk.launcher2");
        mConfig.writeToIntent(intent);
        sendBroadcast(intent);
        updateLabels();
        if (showToast) {
            Toast.makeText(this, "Đã áp dụng SmoothOrigin! Hãy thử đóng mở và chuyển app.", Toast.LENGTH_SHORT).show();
        }
    }

    private void bindListeners(Button btnReset, Button btnApply) {
        mMasterSwitch.setOnCheckedChangeListener((v, checked) -> {
            if (mUpdatingUi) return;
            mConfig.enabled = checked;
            saveAndBroadcast(false);
        });

        mBlurGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (mUpdatingUi) return;
            int mode = checkedId - 2000;
            if (mode >= 0 && mode <= 2) {
                mConfig.blurMode = mode;
                saveAndBroadcast(false);
            }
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

    private LinearLayout makeCard(int cardColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(makeRoundedBg(cardColor, dp(24)));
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
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(10));
        return tv;
    }

    private void addSimpleRadio(RadioGroup group, int modeId, String label, int textPrimary) {
        RadioButton rb = new RadioButton(this);
        rb.setId(2000 + modeId);
        rb.setText(label);
        rb.setTextColor(textPrimary);
        rb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        rb.setPadding(dp(8), dp(8), dp(4), dp(8));
        group.addView(rb);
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
        tvHint.setPadding(0, 0, 0, dp(4));
        parent.addView(tvHint);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setPadding(dp(4), dp(4), dp(4), dp(10));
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

    private GradientDrawable makeRoundedBg(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
}
