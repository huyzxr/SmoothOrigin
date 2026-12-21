package com.huyzxr.smoothorigin;

import android.content.Intent;
import android.content.SharedPreferences;

public final class SmoothOriginConfig {
    public static final String PREFS_NAME = "smooth_origin_prefs";
    public static final String ACTION_RELOAD = "com.huyzxr.smoothorigin.ACTION_RELOAD";

    public static final int BLUR_OFF = 0;
    public static final int BLUR_SUBTLE = 1;
    public static final int BLUR_STOCK = 2;

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_KEEP_STOCK_ANIM = "keep_stock_anim"; // 100% stock OriginOS animations + 120Hz smooth engine
    public static final String KEY_BURST_GUARD = "burst_guard";         // adaptive anti-hitch during rapid multi-app switching
    public static final String KEY_VPERF_BOOST = "vperf_boost";         // native QuickstepVPerfProxy early boost
    public static final String KEY_LOW_LATENCY = "low_latency";         // DeferFrame 3 -> 1 frame without trimming visuals
    public static final String KEY_SPEED = "speed_scale";               // 0.50f .. 1.80f (custom mode)
    public static final String KEY_BOUNCE = "bounce_offset";            // -0.10f .. +0.10f (custom mode)
    public static final String KEY_WP_ZOOM = "wallpaper_zoom";          // 1.00f .. 1.15f (custom mode)
    public static final String KEY_BLUR_MODE = "blur_mode";             // 0=off, 1=subtle, 2=stock (custom mode)
    public static final String KEY_FAST_SETTLE = "fast_settle";         // trim sub-pixel tail (custom mode)
    public static final String KEY_SOFT_OPEN = "soft_open";             // soft open spring curve (custom mode)
    public static final String KEY_DEBUG_LOG = "debug_log";
    public static final String KEY_THEME = "ui_theme";                  // 0=system, 1=light, 2=dark
    public static final String KEY_LANG = "ui_lang";                    // 0=auto, 1=vi, 2=en, 3=zh, 4=ru

    public boolean enabled = true;
    public boolean keepStockAnim = true;
    public boolean burstGuard = true;
    public boolean vperfBoost = true;
    public boolean lowLatency = true;
    public float speedScale = 1.00f;
    public float bounceOffset = 0.00f;
    public float wallpaperZoom = PROFILE_SMOOTH.defaultWallpaperZoom;
    public int blurMode = BLUR_STOCK;
    public boolean fastSettle = false;
    public boolean softOpen = true;
    public boolean debugLog = false;
    public int uiTheme = THEME_SYSTEM;
    public int uiLang = AppStrings.LANG_AUTO;

    public static final class Profile {
        // Open app: [centX, centY, width, heightCP, alpha, radius]
        public final float[] openDamping;
        public final float[] openStiffness;
        public final long openAlphaDelayMs;
        public final long openHeightDelayMs;

        // Close app: [centX, centY, width, heightCP, alpha, radius]
        public final float[] closeDamping;
        public final float[] closeStiffness;
        public final long closeAlphaDelayMs;
        public final long closeHeightDelayMs;
        public final float closeAlphaStartRatio;
        public final float closeAlphaEndRatio;
        public final float springBackDecayRatio;

        // Wallpaper & Home screen scale
        public final float openWpDamping;
        public final float openWpStiffness;
        public final float closeWpDamping;
        public final float closeWpStiffness;
        public final float openLauncherDamping;
        public final float openLauncherStiffness;
        public final float closeLauncherDamping;
        public final float closeLauncherStiffness;
        public final float defaultWallpaperZoom;
        public final float homeIconEndScale;
        public final float subtleBlurRadius;

        // Gesture / Recents AnimationArgProvider
        public final int argScaleStiffness;
        public final float argScaleDamping;
        public final int argReturnStiffnessX;
        public final float argReturnDampingX;
        public final int argReturnStiffnessY;
        public final float argReturnDampingY;
        public final float argFlingFriction;

        public Profile(
                float[] openDamping, float[] openStiffness, long openAlphaDelayMs, long openHeightDelayMs,
                float[] closeDamping, float[] closeStiffness, long closeAlphaDelayMs, long closeHeightDelayMs,
                float closeAlphaStartRatio, float closeAlphaEndRatio, float springBackDecayRatio,
                float openWpDamping, float openWpStiffness, float closeWpDamping, float closeWpStiffness,
                float openLauncherDamping, float openLauncherStiffness, float closeLauncherDamping, float closeLauncherStiffness,
                float defaultWallpaperZoom, float homeIconEndScale, float subtleBlurRadius,
                int argScaleStiffness, float argScaleDamping,
                int argReturnStiffnessX, float argReturnDampingX,
                int argReturnStiffnessY, float argReturnDampingY,
                float argFlingFriction) {
            this.openDamping = openDamping;
            this.openStiffness = openStiffness;
            this.openAlphaDelayMs = openAlphaDelayMs;
            this.openHeightDelayMs = openHeightDelayMs;
            this.closeDamping = closeDamping;
            this.closeStiffness = closeStiffness;
            this.closeAlphaDelayMs = closeAlphaDelayMs;
            this.closeHeightDelayMs = closeHeightDelayMs;
            this.closeAlphaStartRatio = closeAlphaStartRatio;
            this.closeAlphaEndRatio = closeAlphaEndRatio;
            this.springBackDecayRatio = springBackDecayRatio;
            this.openWpDamping = openWpDamping;
            this.openWpStiffness = openWpStiffness;
            this.closeWpDamping = closeWpDamping;
            this.closeWpStiffness = closeWpStiffness;
            this.openLauncherDamping = openLauncherDamping;
            this.openLauncherStiffness = openLauncherStiffness;
            this.closeLauncherDamping = closeLauncherDamping;
            this.closeLauncherStiffness = closeLauncherStiffness;
            this.defaultWallpaperZoom = defaultWallpaperZoom;
            this.homeIconEndScale = homeIconEndScale;
            this.subtleBlurRadius = subtleBlurRadius;
            this.argScaleStiffness = argScaleStiffness;
            this.argScaleDamping = argScaleDamping;
            this.argReturnStiffnessX = argReturnStiffnessX;
            this.argReturnDampingX = argReturnDampingX;
            this.argReturnStiffnessY = argReturnStiffnessY;
            this.argReturnDampingY = argReturnDampingY;
            this.argFlingFriction = argFlingFriction;
        }
    }

    // Snappy 120Hz Smooth Profile (when softOpen is OFF):
    public static final Profile PROFILE_SMOOTH = new Profile(
            new float[]{0.93f, 0.93f, 0.94f, 0.95f, 1.00f, 0.94f},
            new float[]{440f,  440f,  420f,  460f,  950f,  430f},
            0L, 0L,
            new float[]{0.91f, 0.90f, 0.92f, 0.93f, 1.00f, 0.92f},
            new float[]{365f,  350f,  390f,  425f,  520f,  395f},
            18L, 0L,
            0.42f, 0.94f, 2.60f,
            0.98f, 310f, 0.98f, 295f,
            0.97f, 350f, 0.96f, 325f,
            1.05f, 0.94f, 24f,
            360, 0.92f, 360, 0.91f, 345, 0.90f, 4.6f
    );

    // Silky Soft-Landing Open Profile (default ON):
    // Glides open smoothly (~310-350ms, d=0.95-0.96, k=330-365) with instant alpha handoff
    // (alphaDelay=0ms, alpha k=950) so the app window fades in cleanly without lingering on the icon,
    // while keeping close & quick-switch razor-snappy.
    public static final Profile PROFILE_SOFT_OPEN = new Profile(
            new float[]{0.95f, 0.95f, 0.96f, 0.96f, 1.00f, 0.96f},
            new float[]{345f,  345f,  330f,  365f,  950f,  340f},
            0L, 0L,
            new float[]{0.91f, 0.90f, 0.92f, 0.93f, 1.00f, 0.92f},
            new float[]{365f,  350f,  390f,  425f,  520f,  395f},
            18L, 0L,
            0.42f, 0.94f, 2.60f,
            0.98f, 285f, 0.98f, 295f,
            0.97f, 320f, 0.96f, 325f,
            1.05f, 0.94f, 24f,
            360, 0.92f, 360, 0.91f, 345, 0.90f, 4.6f
    );

    public Profile getProfile() {
        return softOpen ? PROFILE_SOFT_OPEN : PROFILE_SMOOTH;
    }

    public float adjustDamping(float baseDamping, boolean isAlpha) {
        if (isAlpha) {
            // Alpha MUST be critically damped (>= 1.0) so it never overshoots outside [0, 1]
            return clamp(Math.max(1.00f, baseDamping), 1.00f, 1.15f);
        }
        return clamp(baseDamping + bounceOffset, 0.72f, 1.20f);
    }

    // Spring natural frequency w = sqrt(stiffness), so speed multiplier v scales stiffness by v^2
    public float adjustStiffness(float baseStiffness) {
        float mult = speedScale * speedScale;
        return clamp(baseStiffness * mult, 120f, 2400f);
    }

    public long adjustDelay(long baseDelayMs) {
        if (baseDelayMs <= 0L) return 0L;
        return Math.max(0L, Math.round(baseDelayMs / Math.max(0.5f, speedScale)));
    }

    public void resetDefaults() {
        enabled = true;
        keepStockAnim = true;
        burstGuard = true;
        vperfBoost = true;
        lowLatency = true;
        speedScale = 1.00f;
        bounceOffset = 0.00f;
        wallpaperZoom = PROFILE_SMOOTH.defaultWallpaperZoom;
        blurMode = BLUR_STOCK;
        fastSettle = false;
        softOpen = true;
    }

    public void loadFromPrefs(SharedPreferences prefs) {
        if (prefs == null) return;
        enabled = prefs.getBoolean(KEY_ENABLED, true);
        keepStockAnim = prefs.getBoolean(KEY_KEEP_STOCK_ANIM, true);
        burstGuard = prefs.getBoolean(KEY_BURST_GUARD, true);
        vperfBoost = prefs.getBoolean(KEY_VPERF_BOOST, true);
        lowLatency = prefs.getBoolean(KEY_LOW_LATENCY, true);
        speedScale = clamp(prefs.getFloat(KEY_SPEED, 1.00f), 0.50f, 1.80f);
        bounceOffset = clamp(prefs.getFloat(KEY_BOUNCE, 0.00f), -0.10f, 0.10f);
        wallpaperZoom = clamp(prefs.getFloat(KEY_WP_ZOOM, PROFILE_SMOOTH.defaultWallpaperZoom), 1.00f, 1.15f);
        blurMode = prefs.getInt(KEY_BLUR_MODE, BLUR_STOCK);
        fastSettle = prefs.getBoolean(KEY_FAST_SETTLE, false);
        softOpen = prefs.getBoolean(KEY_SOFT_OPEN, true);
        debugLog = prefs.getBoolean(KEY_DEBUG_LOG, false);
        uiTheme = prefs.getInt(KEY_THEME, THEME_SYSTEM);
        uiLang = prefs.getInt(KEY_LANG, AppStrings.LANG_AUTO);
    }

    public void saveToPrefs(SharedPreferences prefs) {
        if (prefs == null) return;
        prefs.edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putBoolean(KEY_KEEP_STOCK_ANIM, keepStockAnim)
                .putBoolean(KEY_BURST_GUARD, burstGuard)
                .putBoolean(KEY_VPERF_BOOST, vperfBoost)
                .putBoolean(KEY_LOW_LATENCY, lowLatency)
                .putFloat(KEY_SPEED, speedScale)
                .putFloat(KEY_BOUNCE, bounceOffset)
                .putFloat(KEY_WP_ZOOM, wallpaperZoom)
                .putInt(KEY_BLUR_MODE, blurMode)
                .putBoolean(KEY_FAST_SETTLE, fastSettle)
                .putBoolean(KEY_SOFT_OPEN, softOpen)
                .putBoolean(KEY_DEBUG_LOG, debugLog)
                .putInt(KEY_THEME, uiTheme)
                .putInt(KEY_LANG, uiLang)
                .apply();
    }

    public void writeToIntent(Intent intent) {
        intent.putExtra(KEY_ENABLED, enabled);
        intent.putExtra(KEY_KEEP_STOCK_ANIM, keepStockAnim);
        intent.putExtra(KEY_BURST_GUARD, burstGuard);
        intent.putExtra(KEY_VPERF_BOOST, vperfBoost);
        intent.putExtra(KEY_LOW_LATENCY, lowLatency);
        intent.putExtra(KEY_SPEED, speedScale);
        intent.putExtra(KEY_BOUNCE, bounceOffset);
        intent.putExtra(KEY_WP_ZOOM, wallpaperZoom);
        intent.putExtra(KEY_BLUR_MODE, blurMode);
        intent.putExtra(KEY_FAST_SETTLE, fastSettle);
        intent.putExtra(KEY_SOFT_OPEN, softOpen);
        intent.putExtra(KEY_DEBUG_LOG, debugLog);
    }

    public void readFromIntent(Intent intent) {
        if (intent == null) return;
        enabled = intent.getBooleanExtra(KEY_ENABLED, enabled);
        keepStockAnim = intent.getBooleanExtra(KEY_KEEP_STOCK_ANIM, keepStockAnim);
        burstGuard = intent.getBooleanExtra(KEY_BURST_GUARD, burstGuard);
        vperfBoost = intent.getBooleanExtra(KEY_VPERF_BOOST, vperfBoost);
        lowLatency = intent.getBooleanExtra(KEY_LOW_LATENCY, lowLatency);
        speedScale = clamp(intent.getFloatExtra(KEY_SPEED, speedScale), 0.50f, 1.80f);
        bounceOffset = clamp(intent.getFloatExtra(KEY_BOUNCE, bounceOffset), -0.10f, 0.10f);
        wallpaperZoom = clamp(intent.getFloatExtra(KEY_WP_ZOOM, wallpaperZoom), 1.00f, 1.15f);
        blurMode = intent.getIntExtra(KEY_BLUR_MODE, blurMode);
        fastSettle = intent.getBooleanExtra(KEY_FAST_SETTLE, fastSettle);
        softOpen = intent.getBooleanExtra(KEY_SOFT_OPEN, softOpen);
        debugLog = intent.getBooleanExtra(KEY_DEBUG_LOG, debugLog);
    }

    public static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
