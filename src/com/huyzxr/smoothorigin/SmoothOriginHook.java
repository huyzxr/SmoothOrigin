package com.huyzxr.smoothorigin;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.RectF;
import android.os.Build;
import android.view.animation.PathInterpolator;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class SmoothOriginHook implements IXposedHookLoadPackage {
    private static final String TAG = "SmoothOrigin";
    private static final String MODULE_PKG = "com.huyzxr.smoothorigin";
    private static final String LAUNCHER_PKG = "com.bbk.launcher2";

    private static volatile XSharedPreferences sPrefs;
    private static final SmoothOriginConfig sConfig = new SmoothOriginConfig();
    private static volatile boolean sReceiverRegistered = false;
    private static volatile long sLastTransitionMs = 0L;
    private static volatile long sLastVPerfBoostMs = 0L;
    private static volatile Object sVPerfProxyInstance = null;
    private static volatile java.lang.reflect.Method sVPerfBoostAsync = null;

    // Silky ease-out interpolator for alpha/fade blending
    private static final PathInterpolator SMOOTH_ALPHA_INTERPOLATOR =
            new PathInterpolator(0.20f, 0.0f, 0.0f, 1.0f);

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (MODULE_PKG.equals(lpparam.packageName)) {
            hookSelf(lpparam);
            return;
        }
        if (!LAUNCHER_PKG.equals(lpparam.packageName)) {
            return;
        }

        initPrefs();
        XposedBridge.log(TAG + ": Hooking " + LAUNCHER_PKG + " (SmoothOrigin 120Hz v1.5.1)");

        hookApplicationForLiveReload(lpparam);
        hookParamProvider(lpparam);
        hookSurfaceFlingerTransitions(lpparam);
        hookRectFSpringAnim(lpparam);
        hookAnimationArgProvider(lpparam);
        hookDragLayerScale(lpparam);
        hookRefreshRateNoDowngrade(lpparam);
        hookDeferFrameCount(lpparam);
        hookMotionBlurAndGpuRelief(lpparam);
        initVPerfLaunchBooster(lpparam.classLoader);
    }

    private static void initVPerfLaunchBooster(ClassLoader cl) {
        try {
            Class<?> proxyCls = XposedHelpers.findClass("com.android.quickstep.perf.QuickstepVPerfProxy", cl);
            java.lang.reflect.Method getInst = proxyCls.getDeclaredMethod("getInstance");
            getInst.setAccessible(true);
            Object inst = getInst.invoke(null);
            java.lang.reflect.Method boostM = proxyCls.getDeclaredMethod("boostAsync", int.class);
            boostM.setAccessible(true);
            sVPerfProxyInstance = inst;
            sVPerfBoostAsync = boostM;
            XposedBridge.log(TAG + ": Wired QuickstepVPerfProxy.boostAsync() (Early App-Launch Boost)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": initVPerfLaunchBooster note: " + t);
        }
    }

    private static void triggerEarlyLaunchBoostIfAllowed(SmoothOriginConfig cfg) {
        if (!cfg.enabled || !cfg.softOpen) return;
        Object inst = sVPerfProxyInstance;
        java.lang.reflect.Method m = sVPerfBoostAsync;
        if (inst == null || m == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        // Cooldown >= 850ms prevents stacking boosts or causing heat buildup
        if (now - sLastVPerfBoostMs < 850L) return;
        sLastVPerfBoostMs = now;
        try {
            m.invoke(inst, 550);
        } catch (Throwable ignored) {}
    }

    private void hookSelf(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    MODULE_PKG + ".MainActivity",
                    lpparam.classLoader,
                    "isModuleActive",
                    XC_MethodReplacement.returnConstant(Boolean.TRUE)
            );
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": self-hook error: " + t);
        }
    }

    private static void initPrefs() {
        try {
            XSharedPreferences prefs = new XSharedPreferences(MODULE_PKG, SmoothOriginConfig.PREFS_NAME);
            prefs.makeWorldReadable();
            sPrefs = prefs;
            sConfig.loadFromPrefs(prefs);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": initPrefs error: " + t);
        }
    }

    // Zero disk I/O on the 120Hz animation hot path; live updates arrive via BroadcastReceiver
    private static SmoothOriginConfig getConfig() {
        return sConfig;
    }

    private void hookApplicationForLiveReload(final XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    Application.class,
                    "onCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (sReceiverRegistered) return;
                            sReceiverRegistered = true;
                            try {
                                Application app = (Application) param.thisObject;
                                BroadcastReceiver receiver = new BroadcastReceiver() {
                                    @Override
                                    public void onReceive(Context context, Intent intent) {
                                        if (intent == null || !SmoothOriginConfig.ACTION_RELOAD.equals(intent.getAction())) {
                                            return;
                                        }
                                        sConfig.readFromIntent(intent);
                                        if (sConfig.debugLog) {
                                            XposedBridge.log(TAG + ": Live reload: enabled=" + sConfig.enabled
                                                    + " speed=" + sConfig.speedScale
                                                    + " bounce=" + sConfig.bounceOffset
                                                    + " wpZoom=" + sConfig.wallpaperZoom
                                                    + " fastSettle=" + sConfig.fastSettle
                                                    + " blur=" + sConfig.blurMode);
                                        }
                                        refreshLauncherParamCache(lpparam.classLoader);
                                    }
                                };
                                IntentFilter filter = new IntentFilter(SmoothOriginConfig.ACTION_RELOAD);
                                if (Build.VERSION.SDK_INT >= 33) {
                                    app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                                } else {
                                    app.registerReceiver(receiver, filter);
                                }
                            } catch (Throwable t) {
                                XposedBridge.log(TAG + ": registerReceiver failed: " + t);
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookApplication failed: " + t);
        }
    }

    private static void refreshLauncherParamCache(ClassLoader cl) {
        try {
            Class<?> kaClass = XposedHelpers.findClass("k.a", cl);
            Object kaInstance = XposedHelpers.callStaticMethod(kaClass, "c");
            if (kaInstance != null) {
                int curType = XposedHelpers.getIntField(kaInstance, "b");
                XposedHelpers.callMethod(kaInstance, "k", curType);
            }
        } catch (Throwable t) {
            if (sConfig.debugLog) {
                XposedBridge.log(TAG + ": refreshLauncherParamCache note: " + t);
            }
        }
    }

    /**
     * Hook 1: Intercept OriginOS 6 AnimParamProvider (l.a) property readers.
     * Covers open/close, side quick-switch (l.r), wallpaper zoom, launcher zoom,
     * blur clarity, alpha ratios, minVisibleChange, and spring-back decay.
     */
    private void hookParamProvider(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            Class<?> laClass = XposedHelpers.findClass("l.a", lpparam.classLoader);

            XposedHelpers.findAndHookMethod(
                    laClass,
                    "v",
                    String.class,
                    float.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            String key = (String) param.args[0];
                            if (key == null) return;
                            float orig = (Float) param.getResult();
                            Float mapped = mapFloatParam(cfg, key, orig);
                            if (mapped != null) {
                                param.setResult(mapped);
                            }
                        }
                    }
            );

            XposedHelpers.findAndHookMethod(
                    laClass,
                    "v0",
                    String.class,
                    long.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            String key = (String) param.args[0];
                            if (key == null) return;
                            Long mapped = mapLongParam(cfg, key);
                            if (mapped != null) {
                                param.setResult(mapped);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked l.a (AnimParamProvider)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookParamProvider failed: " + t);
        }
    }

    private static Float mapFloatParam(SmoothOriginConfig cfg, String key, float orig) {
        SmoothOriginConfig.Profile p = cfg.getProfile();

        // --- OPEN APP PARAMS ---
        if (key.startsWith("open.persist.rect.")) {
            switch (key) {
                case "open.persist.rect.centerx.dampingradio":
                    return cfg.adjustDamping(p.openDamping[0], false);
                case "open.persist.rect.centery.dampingradio":
                    return cfg.adjustDamping(p.openDamping[1], false);
                case "open.persist.rect.width.dampingradio":
                    return cfg.adjustDamping(p.openDamping[2], false);
                case "open.persist.rect.heightclipprogress.dampingradio":
                    return cfg.adjustDamping(p.openDamping[3], false);
                case "open.persist.rect.alpha.dampingradio":
                    return cfg.adjustDamping(p.openDamping[4], true);
                case "open.persist.rect.cornerradius.dampingradio":
                    return cfg.adjustDamping(p.openDamping[5], false);

                case "open.persist.rect.centerx.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[0]);
                case "open.persist.rect.centery.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[1]);
                case "open.persist.rect.width.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[2]);
                case "open.persist.rect.heightclipprogress.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[3]);
                case "open.persist.rect.alpha.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[4]);
                case "open.persist.rect.cornerradius.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[5]);

                case "open.persist.rect.centerX.minvisiblechange":
                case "open.persist.rect.centerY.minvisiblechange":
                case "open.persist.rect.width.minvisiblechange":
                    return cfg.fastSettle ? Math.max(orig, 1.8f) : null;
                case "open.persist.rect.heightclip.minvisiblechange":
                    return cfg.fastSettle ? Math.max(orig, 0.014f) : null;

                case "open.persist.rect.wallpaperscale.dampingradio":
                    return cfg.adjustDamping(p.openWpDamping, false);
                case "open.persist.rect.wallpaperscale.stiffness":
                    return cfg.adjustStiffness(p.openWpStiffness);
                case "open.persist.rect.launcherscale.dampingradio":
                    return cfg.adjustDamping(p.openLauncherDamping, false);
                case "open.persist.rect.launcherscale.stiffness":
                    return cfg.adjustStiffness(p.openLauncherStiffness);

                case "open.persist.rect.blurclarity.dampingradio":
                case "open.persist.rect.nrt_winBlur.dampingRatio":
                    return 1.00f;
                case "open.persist.rect.nrt_winBlur.radiusStart":
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) return 0f;
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE) return p.subtleBlurRadius;
                    return null;
                case "open.persist.rect.nrt_winBlur.stiffnes":
                    return cfg.adjustStiffness(520f);
                case "open.persist.rect.blurclarity.start":
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) return 1.0f;
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE) return 0.78f;
                    return null;
                case "open.persist.rect.blurclarity.stiffness":
                    return cfg.adjustStiffness(280f);
                default:
                    return null;
            }
        }

        // --- CLOSE APP PARAMS ---
        if (key.startsWith("persist.rect.")) {
            switch (key) {
                case "persist.rect.centerx.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[0], false);
                case "persist.rect.centery.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[1], false);
                case "persist.rect.width.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[2], false);
                case "persist.rect.heightclipprogress.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[3], false);
                case "persist.rect.alpha.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[4], true);
                case "persist.rect.cornerradius.dampingradio":
                    return cfg.adjustDamping(p.closeDamping[5], false);

                case "persist.rect.centerx.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[0]);
                case "persist.rect.centery.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[1]);
                case "persist.rect.width.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[2]);
                case "persist.rect.heightclipprogress.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[3]);
                case "persist.rect.alpha.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[4]);
                case "persist.rect.cornerradius.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[5]);

                case "persist.rect.centerX.minvisiblechange":
                case "persist.rect.centerY.minvisiblechange":
                case "persist.rect.width.minvisiblechange":
                    return cfg.fastSettle ? Math.max(orig, 2.2f) : null;
                case "persist.rect.heightclip.minvisiblechange":
                    return cfg.fastSettle ? Math.max(orig, 0.015f) : null;

                case "persist.rect.wallpaperscale.dampingradio":
                    return cfg.adjustDamping(p.closeWpDamping, false);
                case "persist.rect.wallpaperscale.stiffness":
                    return cfg.adjustStiffness(p.closeWpStiffness);
                case "persist.rect.launcherscale.dampingradio":
                    return cfg.adjustDamping(p.closeLauncherDamping, false);
                case "persist.rect.launcherscale.stiffness":
                    return cfg.adjustStiffness(p.closeLauncherStiffness);
                case "persist.rect.wallpaper.startscale":
                    return cfg.wallpaperZoom;
                case "persist.rect.blurclarity.dampingradio":
                    return 1.00f;
                case "persist.rect.blurclarity.start":
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) return 1.0f;
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE) return 0.75f;
                    return null;
                case "persist.rect.blurclarity.stiffness":
                    return cfg.adjustStiffness(300f);
                default:
                    return null;
            }
        }

        // --- CLOSE WINDOW BLUR PARAMS ---
        if (key.startsWith("close.persist.rect.nrt_winBlur.")) {
            switch (key) {
                case "close.persist.rect.nrt_winBlur.radiusStart":
                case "close.persist.rect.nrt_winBlur.radiusEnd":
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) return 0f;
                    if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE) return Math.min(orig, p.subtleBlurRadius);
                    return null;
                case "close.persist.rect.nrt_winBlur.dampingRatio":
                    return 1.00f;
                case "close.persist.rect.nrt_winBlur.stiffnes":
                    return cfg.adjustStiffness(520f);
                default:
                    return null;
            }
        }

        // --- OVERLAPPING / RAPID CONSECUTIVE APP SWITCH PARAMS (l.m) ---
        if (key.startsWith("multiple.open.persist.rect.")) {
            switch (key) {
                case "multiple.open.persist.rect.CENTER.X.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.93f, p.openDamping[0]), false);
                case "multiple.open.persist.rect.CENTER.Y.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.93f, p.openDamping[1]), false);
                case "multiple.open.persist.rect.WIDTH.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.94f, p.openDamping[2]), false);
                case "multiple.open.persist.rect.HEIGHT.CLIP.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.94f, p.openDamping[3]), false);
                case "multiple.open.persist.rect.ALPHA.damping.ratio":
                    return cfg.adjustDamping(p.openDamping[4], true);
                case "multiple.open.persist.rect.CORNER.RADIUS.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.94f, p.openDamping[5]), false);
                case "multiple.open.persist.rect.CENTER.X.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[0] * 1.15f);
                case "multiple.open.persist.rect.CENTER.Y.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[1] * 1.15f);
                case "multiple.open.persist.rect.WIDTH.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[2] * 1.15f);
                case "multiple.open.persist.rect.HEIGHT.CLIP.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[3] * 1.15f);
                case "multiple.open.persist.rect.ALPHA.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[4]);
                case "multiple.open.persist.rect.CORNER.RADIUS.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[5] * 1.15f);
                default:
                    return null;
            }
        }
        if (key.startsWith("multiple.close.persist.rect.")) {
            switch (key) {
                case "multiple.close.persist.rect.CENTER.X.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.92f, p.closeDamping[0]), false);
                case "multiple.close.persist.rect.CENTER.Y.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.92f, p.closeDamping[1]), false);
                case "multiple.close.persist.rect.WIDTH.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.93f, p.closeDamping[2]), false);
                case "multiple.close.persist.rect.HEIGHT.CLIP.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.93f, p.closeDamping[3]), false);
                case "multiple.close.persist.rect.ALPHA.damping.ratio":
                    return cfg.adjustDamping(p.closeDamping[4], true);
                case "multiple.close.persist.rect.CORNER.RADIUS.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.93f, p.closeDamping[5]), false);
                case "multiple.close.persist.rect.CENTER.X.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[0] * 1.20f);
                case "multiple.close.persist.rect.CENTER.Y.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[1] * 1.20f);
                case "multiple.close.persist.rect.WIDTH.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[2] * 1.18f);
                case "multiple.close.persist.rect.HEIGHT.CLIP.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[3] * 1.18f);
                case "multiple.close.persist.rect.ALPHA.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[4]);
                case "multiple.close.persist.rect.CORNER.RADIUS.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[5] * 1.18f);
                default:
                    return null;
            }
        }

        // --- QUICK SWITCH / SIDE APP SWITCH PARAMS (l.r) ---
        if (key.startsWith("right.side.open.persist.rect.")) {
            switch (key) {
                case "right.side.open.persist.rect.CENTER.X.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.86f, p.openDamping[0]), false);
                case "right.side.open.persist.rect.CENTER.Y.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.86f, p.openDamping[1]), false);
                case "right.side.open.persist.rect.WIDTH.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.88f, p.openDamping[2]), false);
                case "right.side.open.persist.rect.HEIGHT.CLIP.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.88f, p.openDamping[3]), false);
                case "right.side.open.persist.rect.ALPHA.damping.ratio":
                    return cfg.adjustDamping(p.openDamping[4], true);
                case "right.side.open.persist.rect.CORNER.RADIUS.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.88f, p.openDamping[5]), false);
                case "right.side.open.persist.rect.CENTER.X.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[0] * 1.12f);
                case "right.side.open.persist.rect.CENTER.Y.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[1] * 1.12f);
                case "right.side.open.persist.rect.WIDTH.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[2] * 1.12f);
                case "right.side.open.persist.rect.HEIGHT.CLIP.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[3] * 1.12f);
                case "right.side.open.persist.rect.ALPHA.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[4]);
                case "right.side.open.persist.rect.CORNER.RADIUS.stiffness":
                    return cfg.adjustStiffness(p.openStiffness[5] * 1.12f);
                default:
                    return null;
            }
        }
        if (key.startsWith("right.side.close.persist.rect.")) {
            switch (key) {
                case "right.side.close.persist.rect.CENTER.X.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.84f, p.closeDamping[0]), false);
                case "right.side.close.persist.rect.CENTER.Y.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.84f, p.closeDamping[1]), false);
                case "right.side.close.persist.rect.WIDTH.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.86f, p.closeDamping[2]), false);
                case "right.side.close.persist.rect.HEIGHT.CLIP.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.86f, p.closeDamping[3]), false);
                case "right.side.close.persist.rect.ALPHA.damping.ratio":
                    return cfg.adjustDamping(p.closeDamping[4], true);
                case "right.side.close.persist.rect.CORNER.RADIUS.damping.ratio":
                    return cfg.adjustDamping(Math.max(0.86f, p.closeDamping[5]), false);
                case "right.side.close.persist.rect.CENTER.X.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[0] * 1.18f);
                case "right.side.close.persist.rect.CENTER.Y.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[1] * 1.18f);
                case "right.side.close.persist.rect.WIDTH.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[2] * 1.15f);
                case "right.side.close.persist.rect.HEIGHT.CLIP.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[3] * 1.15f);
                case "right.side.close.persist.rect.ALPHA.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[4]);
                case "right.side.close.persist.rect.CORNER.RADIUS.stiffness":
                    return cfg.adjustStiffness(p.closeStiffness[5] * 1.15f);
                default:
                    return null;
            }
        }

        // --- GENERAL CLOSE / RECENTS BLEND PARAMS ---
        if ("closeapp.alpha.start.ratio".equals(key)) {
            return p.closeAlphaStartRatio;
        }
        if ("closeapp.alpha.end.ratio".equals(key)) {
            return p.closeAlphaEndRatio;
        }
        if ("spring.back.decay.ratio".equals(key)) {
            return p.springBackDecayRatio;
        }
        if ("persist.launcher.to.recent.wp.endscale".equals(key)) {
            return cfg.wallpaperZoom;
        }
        return null;
    }

    private static Long mapLongParam(SmoothOriginConfig cfg, String key) {
        SmoothOriginConfig.Profile p = cfg.getProfile();
        if ("open.persist.rect.alpha.start.time".equals(key)
                || "right.side.open.persist.rect.ALPHA.start.time".equals(key)
                || "multiple.open.persist.rect.ALPHA.start.time".equals(key)) {
            return cfg.adjustDelay(p.openAlphaDelayMs);
        }
        if ("open.persist.rect.heightclipprogress.start.time".equals(key)) {
            return cfg.adjustDelay(p.openHeightDelayMs);
        }
        if ("persist.rect.alpha.start.time".equals(key)
                || "right.side.close.persist.rect.ALPHA.start.time".equals(key)
                || "multiple.close.persist.rect.ALPHA.start.time".equals(key)) {
            return cfg.adjustDelay(p.closeAlphaDelayMs);
        }
        if ("persist.rect.heightclipprogress.start.time".equals(key)) {
            return cfg.adjustDelay(p.closeHeightDelayMs);
        }
        return null;
    }

    /**
     * Hook 2: Direct real-time intercept of SurfaceFlinger transitions.
     * Patches spring curves AND trims sub-pixel settling tails (minVisibleChange)
     * so rapid app-close -> app-open transitions release immediately without stutter.
     */
    private void hookSurfaceFlingerTransitions(XC_LoadPackage.LoadPackageParam lpparam) {
        XC_MethodHook sfHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                SmoothOriginConfig cfg = getConfig();
                if (!cfg.enabled) return;
                Object cObj = null;
                for (Object arg : param.args) {
                    if (arg != null && "apptransition.c".equals(arg.getClass().getName())) {
                        cObj = arg;
                        break;
                    }
                }
                if (cObj != null) {
                    patchTransitionConfig(cfg, cObj, param.thisObject.getClass().getSimpleName());
                }
            }
        };

        try {
            Class<?> cClass = XposedHelpers.findClass("apptransition.c", lpparam.classLoader);
            Class<?> aClass = XposedHelpers.findClass("apptransition.a", lpparam.classLoader);

            XposedHelpers.findAndHookConstructor(
                    "apptransition.sfanim.WindowTransition",
                    lpparam.classLoader,
                    int.class, cClass,
                    sfHook
            );
            XposedHelpers.findAndHookConstructor(
                    "apptransition.sfanim.LauncherAppTransition2",
                    lpparam.classLoader,
                    int.class, aClass, cClass,
                    sfHook
            );
            XposedHelpers.findAndHookConstructor(
                    "n.l",
                    lpparam.classLoader,
                    cClass,
                    sfHook
            );
            XposedBridge.log(TAG + ": Hooked SF transitions (WindowTransition, LauncherAppTransition2, n.l)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookSurfaceFlingerTransitions failed: " + t);
        }
    }

    private static void patchTransitionConfig(SmoothOriginConfig cfg, Object cObj, String source) {
        try {
            RectF startRect = (RectF) XposedHelpers.getObjectField(cObj, "d");
            RectF targetRect = (RectF) XposedHelpers.getObjectField(cObj, "e");
            float[] r = (float[]) XposedHelpers.getObjectField(cObj, "r");
            if (r == null || r.length < 12) return;

            boolean isOpen;
            if (startRect != null && targetRect != null) {
                float startArea = Math.abs(startRect.width() * startRect.height());
                float targetArea = Math.abs(targetRect.width() * targetRect.height());
                if (Math.abs(targetArea - startArea) > 100f) {
                    isOpen = targetArea > startArea;
                } else {
                    isOpen = XposedHelpers.getBooleanField(cObj, "c");
                }
            } else {
                isOpen = XposedHelpers.getBooleanField(cObj, "c");
            }

            SmoothOriginConfig.Profile p = cfg.getProfile();
            float[] damping = isOpen ? p.openDamping : p.closeDamping;
            float[] stiffness = isOpen ? p.openStiffness : p.closeStiffness;

            // Patch damping [0..5] and stiffness [6..11]; preserve startVelocity [18..23]
            for (int i = 0; i < 6; i++) {
                boolean isAlpha = (i == 4);
                r[i] = cfg.adjustDamping(damping[i], isAlpha);
                r[i + 6] = cfg.adjustStiffness(stiffness[i]);
            }

            long nowMs = android.os.SystemClock.uptimeMillis();
            boolean isRapidBurst = (nowMs - sLastTransitionMs) < 1600L;
            sLastTransitionMs = nowMs;

            // Trigger early native VPerf CPU/GPU/RenderThread boost on app OPEN to cut Cold Start latency
            if (isOpen) {
                triggerEarlyLaunchBoostIfAllowed(cfg);
            }

            // Fast-Settle: keep CLOSE & rapid bursts razor-snappy while letting softOpen glide smoothly into first frame
            if (cfg.fastSettle && r.length >= 18) {
                float openMin = isRapidBurst ? 2.4f : (cfg.softOpen ? 1.25f : 1.8f);
                float closeMin = isRapidBurst ? 2.8f : 2.2f;
                r[12] = Math.max(r[12], isOpen ? openMin : closeMin);   // centX (px)
                r[13] = Math.max(r[13], isOpen ? openMin : closeMin);   // centY (px)
                r[14] = Math.max(r[14], isOpen ? openMin : closeMin);   // width (px)
                r[15] = Math.max(r[15], isOpen ? 0.014f : 0.020f);      // heightCP (0..1)
                r[16] = Math.max(r[16], 0.030f);                        // alpha (0..1)
                r[17] = Math.max(r[17], 1.6f);                          // radius (px)
            }

            long[] s = (long[]) XposedHelpers.getObjectField(cObj, "s");
            if (s != null && s.length >= 2) {
                s[0] = cfg.adjustDelay(isOpen ? p.openAlphaDelayMs : p.closeAlphaDelayMs);
                s[1] = cfg.adjustDelay(isOpen ? p.openHeightDelayMs : p.closeHeightDelayMs);
            }

            // Adjust OriginOS frame blur ONLY when frame blur is actually active (D > 0 or E > 0).
            // Never set stiffness J > 0 when minVisiChange K == 0.0f, otherwise native C++
            // _V_NRTransition dyBlur spring never terminates and stalls for the 2000ms watchdog timeout.
            float curStartBlur = XposedHelpers.getFloatField(cObj, "D");
            float curEndBlur = XposedHelpers.getFloatField(cObj, "E");
            boolean hasFrameBlur = (curStartBlur > 0.01f || curEndBlur > 0.01f);
            if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) {
                XposedHelpers.setFloatField(cObj, "D", 0f);
                XposedHelpers.setFloatField(cObj, "E", 0f);
                if (hasFrameBlur) {
                    XposedHelpers.setFloatField(cObj, "I", 1.0f);
                    XposedHelpers.setFloatField(cObj, "J", 0f);
                    XposedHelpers.setFloatField(cObj, "K", Math.max(XposedHelpers.getFloatField(cObj, "K"), 0.5f));
                }
            } else if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE && hasFrameBlur) {
                if (curStartBlur > p.subtleBlurRadius) {
                    XposedHelpers.setFloatField(cObj, "D", p.subtleBlurRadius);
                }
                if (curEndBlur > p.subtleBlurRadius) {
                    XposedHelpers.setFloatField(cObj, "E", p.subtleBlurRadius);
                }
                XposedHelpers.setFloatField(cObj, "I", 1.0f);
                XposedHelpers.setFloatField(cObj, "J", cfg.adjustStiffness(520f));
                XposedHelpers.setFloatField(cObj, "K", Math.max(XposedHelpers.getFloatField(cObj, "K"), 0.5f));
            }

            if (cfg.debugLog) {
                XposedBridge.log(TAG + ": SF " + source + " [" + (isOpen ? "OPEN" : "CLOSE")
                        + "] d=(" + r[0] + "," + r[1] + "," + r[2] + "," + r[3]
                        + ") k=(" + r[6] + "," + r[7] + "," + r[8] + "," + r[9] + ")");
            }
        } catch (Throwable t) {
            if (cfg.debugLog) {
                XposedBridge.log(TAG + ": patchTransitionConfig error: " + t);
            }
        }
    }

    /**
     * Hook 3: RectFSpringAnim.D0() (start) — covers App-to-App Quick Switch,
     * Recents -> App launch, and Break/Interrupt animations when switching apps rapidly.
     */
    private void hookRectFSpringAnim(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "apptransition.utils.RectFSpringAnim",
                    lpparam.classLoader,
                    "D0",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            Object anim = param.thisObject;
                            try {
                                RectF startRect = (RectF) XposedHelpers.getObjectField(anim, "j");
                                RectF targetRect = (RectF) XposedHelpers.getObjectField(anim, "k");
                                if (startRect == null || targetRect == null) return;

                                float startArea = Math.abs(startRect.width() * startRect.height());
                                float targetArea = Math.abs(targetRect.width() * targetRect.height());
                                SmoothOriginConfig.Profile p = cfg.getProfile();

                                float[] d;
                                float[] k;
                                boolean isAppSwitch = false;

                                if (startArea > 1000f && targetArea > 1000f
                                        && Math.max(startArea, targetArea) / Math.min(startArea, targetArea) < 1.38f) {
                                    // App-to-App Quick Switch / horizontal swipe between apps:
                                    // Crisp, smooth, zero-overshoot settle so rapid back-and-forth never stutters
                                    isAppSwitch = true;
                                    float swD = cfg.adjustDamping(Math.max(0.93f, p.openDamping[0]), false);
                                    float swK = cfg.adjustStiffness(Math.max(460f, p.openStiffness[0] * 1.12f));
                                    d = new float[]{swD, swD, swD, swD, 1.00f, swD};
                                    k = new float[]{swK, swK, swK, swK * 1.05f, cfg.adjustStiffness(900f), swK};
                                } else if (targetArea >= startArea) {
                                    d = new float[6];
                                    k = new float[6];
                                    for (int i = 0; i < 6; i++) {
                                        d[i] = cfg.adjustDamping(p.openDamping[i], i == 4);
                                        k[i] = cfg.adjustStiffness(p.openStiffness[i] * 1.08f);
                                    }
                                } else {
                                    d = new float[6];
                                    k = new float[6];
                                    for (int i = 0; i < 6; i++) {
                                        d[i] = cfg.adjustDamping(p.closeDamping[i], i == 4);
                                        k[i] = cfg.adjustStiffness(p.closeStiffness[i] * 1.10f);
                                    }
                                }

                                // Field map: K/Q/d0 = cornerRadius (index 5), L/R/e0 = alpha (index 4)
                                XposedHelpers.setFloatField(anim, "G", d[0]);
                                XposedHelpers.setFloatField(anim, "H", d[1]);
                                XposedHelpers.setFloatField(anim, "I", d[2]);
                                XposedHelpers.setFloatField(anim, "J", d[3]);
                                XposedHelpers.setFloatField(anim, "K", d[5]);
                                XposedHelpers.setFloatField(anim, "L", d[4]);

                                XposedHelpers.setFloatField(anim, "M", k[0]);
                                XposedHelpers.setFloatField(anim, "N", k[1]);
                                XposedHelpers.setFloatField(anim, "O", k[2]);
                                XposedHelpers.setFloatField(anim, "P", k[3]);
                                XposedHelpers.setFloatField(anim, "Q", k[5]);
                                XposedHelpers.setFloatField(anim, "R", k[4]);

                                if (cfg.fastSettle) {
                                    float posMin = isAppSwitch ? 2.5f : 2.0f;
                                    XposedHelpers.setFloatField(anim, "Y", Math.max(XposedHelpers.getFloatField(anim, "Y"), posMin));
                                    XposedHelpers.setFloatField(anim, "Z", Math.max(XposedHelpers.getFloatField(anim, "Z"), posMin));
                                    XposedHelpers.setFloatField(anim, "a0", Math.max(XposedHelpers.getFloatField(anim, "a0"), posMin));
                                    XposedHelpers.setFloatField(anim, "b0", Math.max(XposedHelpers.getFloatField(anim, "b0"), 0.016f));
                                    XposedHelpers.setFloatField(anim, "d0", Math.max(XposedHelpers.getFloatField(anim, "d0"), 1.5f));
                                    XposedHelpers.setFloatField(anim, "e0", Math.max(XposedHelpers.getFloatField(anim, "e0"), 0.03f));
                                }

                                if (cfg.debugLog) {
                                    XposedBridge.log(TAG + ": RectFSpringAnim ["
                                            + (isAppSwitch ? "APP_SWITCH" : (targetArea >= startArea ? "OPEN" : "CLOSE"))
                                            + "] d=" + d[0] + " k=" + k[0]);
                                }
                            } catch (Throwable t) {
                                if (cfg.debugLog) {
                                    XposedBridge.log(TAG + ": RectFSpringAnim hook error: " + t);
                                }
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked RectFSpringAnim.D0() (QuickSwitch / Recents / Interrupt)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookRectFSpringAnim failed: " + t);
        }
    }

    /**
     * Hook 4: Gesture swipe & icon return physics (AnimationArgProvider).
     */
    private void hookAnimationArgProvider(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.quickstep.anim.AnimationArgProvider",
                    lpparam.classLoader,
                    "provide",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            Object arg = param.getResult();
                            if (arg == null) return;
                            try {
                                SmoothOriginConfig.Profile p = cfg.getProfile();
                                XposedHelpers.setIntField(arg, "scaleSpringStiffness", Math.round(cfg.adjustStiffness(p.argScaleStiffness)));
                                XposedHelpers.setFloatField(arg, "scaleSpringDumpingRatio", cfg.adjustDamping(p.argScaleDamping, false));
                                XposedHelpers.setIntField(arg, "returnSpringStiffnessX", Math.round(cfg.adjustStiffness(p.argReturnStiffnessX)));
                                XposedHelpers.setFloatField(arg, "returnSpringDumpingRatioX", cfg.adjustDamping(p.argReturnDampingX, false));
                                XposedHelpers.setIntField(arg, "returnSpringStiffnessY", Math.round(cfg.adjustStiffness(p.argReturnStiffnessY)));
                                XposedHelpers.setFloatField(arg, "returnSpringDumpingRatioY", cfg.adjustDamping(p.argReturnDampingY, false));
                                XposedHelpers.setFloatField(arg, "flingFrictionX", p.argFlingFriction);
                                XposedHelpers.setFloatField(arg, "flingFrictionY", p.argFlingFriction);
                                XposedHelpers.setFloatField(arg, "windowAlphaStartRatio", p.closeAlphaStartRatio);
                                XposedHelpers.setFloatField(arg, "windowAlphaEndRatio", p.closeAlphaEndRatio);
                                XposedHelpers.setObjectField(arg, "windowAlphaInterpolator", SMOOTH_ALPHA_INTERPOLATOR);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked AnimationArgProvider.provide()");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookAnimationArgProvider failed: " + t);
        }
    }

    /**
     * Hook 5: Home screen DragLayer zoom spring physics (k.a -> h()) & end scale (t0.f -> a(Bundle)).
     */
    private void hookDragLayerScale(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "k.a",
                    lpparam.classLoader,
                    "h",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            try {
                                Object mi = XposedHelpers.getObjectField(param.thisObject, "a");
                                if (mi == null) return;
                                SmoothOriginConfig.Profile p = cfg.getProfile();
                                float openD = cfg.adjustDamping(p.openLauncherDamping, false);
                                float openK = cfg.adjustStiffness(p.openLauncherStiffness);
                                float closeD = cfg.adjustDamping(p.closeLauncherDamping, false);
                                float closeK = cfg.adjustStiffness(p.closeLauncherStiffness);

                                XposedHelpers.setFloatField(mi, "A1", openD);
                                XposedHelpers.setFloatField(mi, "B1", openK);
                                XposedHelpers.setFloatField(mi, "C1", openD);
                                XposedHelpers.setFloatField(mi, "D1", openK);

                                XposedHelpers.setFloatField(mi, "Q1", closeD);
                                XposedHelpers.setFloatField(mi, "R1", closeK);
                                XposedHelpers.setFloatField(mi, "S1", closeD);
                                XposedHelpers.setFloatField(mi, "T1", closeK);
                            } catch (Throwable ignored) {
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked k.a.h() (DragLayer Zoom Physics)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookDragLayerScale failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    "t0.f",
                    lpparam.classLoader,
                    "a",
                    android.os.Bundle.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            android.os.Bundle bundle = (android.os.Bundle) param.args[0];
                            if (bundle != null && bundle.containsKey("DRAGLAYER_END_SCALE")) {
                                bundle.putFloat("DRAGLAYER_END_SCALE", cfg.getProfile().homeIconEndScale);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked t0.f.a(Bundle) (Home Icon End Scale)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookDragLayerEndScale failed: " + t);
        }
    }

    /**
     * Hook 6: Prevent OriginOS 6 QuickstepFpsManager / RefreshRateUtils / QuickstepFeatureManager
     * from throttling Launcher / Recents / Gestures down to 60Hz or 90Hz.
     */
    private void hookRefreshRateNoDowngrade(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.quickstep.perf.QuickstepFpsManager",
                    lpparam.classLoader,
                    "setFps",
                    int.class,
                    boolean.class,
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            int reqFps = (Integer) param.args[0];
                            if (reqFps > 0 && reqFps < 120) {
                                param.setResult(Boolean.FALSE);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked QuickstepFpsManager.setFps() (No 60/90Hz Downgrade)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookQuickstepFpsManager failed: " + t);
        }

        try {
            Class<?> rrClass = XposedHelpers.findClass("com.android.quickstep.utils.RefreshRateUtils", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(
                    rrClass,
                    "setFps60Mode",
                    boolean.class,
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (getConfig().enabled && Boolean.TRUE.equals(param.args[0])) {
                                param.setResult(null);
                            }
                        }
                    }
            );
            XposedHelpers.findAndHookMethod(
                    rrClass,
                    "setFps60Mode",
                    android.view.Window.class,
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (getConfig().enabled && Boolean.TRUE.equals(param.args[1])) {
                                param.setResult(null);
                            }
                        }
                    }
            );
            XposedHelpers.findAndHookMethod(
                    rrClass,
                    "setFps90ModeByWindow",
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (getConfig().enabled) {
                                param.setResult(null);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked RefreshRateUtils (Blocked 60Hz/90Hz Locks)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookRefreshRateUtils failed: " + t);
        }

        try {
            Class<?> fmClass = XposedHelpers.findClass("com.android.quickstep.perf.QuickstepFeatureManager", lpparam.classLoader);
            XC_MethodHook zeroCapHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!getConfig().enabled) return;
                    Object res = param.getResult();
                    if (res instanceof Integer) {
                        int fps = (Integer) res;
                        if (fps > 0 && fps < 120) {
                            param.setResult(0);
                        }
                    }
                }
            };
            String[] fpsGetters = new String[]{"getAllFps", "getRecentsFps", "getSysUIPanelFps", "getSysUIPanelFpsForBlur"};
            for (String m : fpsGetters) {
                try {
                    XposedHelpers.findAndHookMethod(fmClass, m, zeroCapHook);
                } catch (Throwable ignored) {}
            }
            XposedBridge.log(TAG + ": Hooked QuickstepFeatureManager FPS caps");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookQuickstepFeatureManager failed: " + t);
        }
    }

    /**
     * Hook 7: Reduce Recents/QuickSwitch gesture frame deferral from 3 frames (~25ms) to 1 frame (~8ms)
     * when Fast-Settle is enabled for snappier gesture-to-app handoff.
     */
    private void hookDeferFrameCount(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.quickstep.utils.DeferFrameUtils",
                    lpparam.classLoader,
                    "getDeferFrameCount",
                    String.class,
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled || !cfg.fastSettle) return;
                            Object res = param.getResult();
                            if (res instanceof Integer && (Integer) res > 1) {
                                param.setResult(1);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked DeferFrameUtils.getDeferFrameCount() (3 -> 1 frame)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookDeferFrameCount failed: " + t);
        }
    }

    /**
     * Hook 8: Eliminate heavy SurfaceFlinger GPU Motion Blur (MBlur:1) & redundant/zero Dynamic Blur (isDyBlur:1)
     * passes that saturate GPU (>8.33ms) and SurfaceFlinger CPU (~98%) during rapid multi-app launches.
     */
    private void hookMotionBlurAndGpuRelief(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            Class<?> b3Class = XposedHelpers.findClass("apptransition.b3", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(
                    b3Class,
                    "f",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (cfg.enabled && cfg.blurMode != SmoothOriginConfig.BLUR_STOCK) {
                                param.setResult(Boolean.FALSE);
                            }
                        }
                    }
            );
            XposedHelpers.findAndHookMethod(
                    b3Class,
                    "g",
                    android.view.SurfaceControl.Transaction.class,
                    android.view.SurfaceControl.class,
                    boolean.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (cfg.enabled && cfg.blurMode != SmoothOriginConfig.BLUR_STOCK
                                    && Boolean.TRUE.equals(param.args[2])) {
                                param.setResult(null);
                            }
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked apptransition.b3 (Disabled Heavy SF MotionBlur)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookMotionBlur failed: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod(
                    "apptransition.sfanim.WindowTransition",
                    lpparam.classLoader,
                    "writeToParcel",
                    android.os.Parcel.class,
                    int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            Object wt = param.thisObject;
                            try {
                                if (cfg.blurMode != SmoothOriginConfig.BLUR_STOCK) {
                                    XposedHelpers.setBooleanField(wt, "o", false); // MBlur = 0
                                }
                                boolean isBurst = (android.os.SystemClock.uptimeMillis() - sLastTransitionMs) < 1600L;
                                if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF || (cfg.fastSettle && isBurst)) {
                                    XposedHelpers.setBooleanField(wt, "u", false); // isDyBlur = 0
                                } else if (XposedHelpers.getBooleanField(wt, "u")) {
                                    Object dyP = XposedHelpers.getObjectField(wt, "v");
                                    if (dyP != null) {
                                        float s = XposedHelpers.getFloatField(dyP, "b");
                                        float e = XposedHelpers.getFloatField(dyP, "c");
                                        if (s <= 0.01f && e <= 0.01f) {
                                            // Never spin up a GPU dyBlur render pass when radius is 0 -> 0
                                            XposedHelpers.setBooleanField(wt, "u", false);
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
            );
            XposedHelpers.findAndHookMethod(
                    "apptransition.sfanim.LauncherAppTransition2",
                    lpparam.classLoader,
                    "writeToParcel",
                    android.os.Parcel.class,
                    int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            SmoothOriginConfig cfg = getConfig();
                            if (!cfg.enabled) return;
                            Object lt = param.thisObject;
                            try {
                                if (cfg.blurMode != SmoothOriginConfig.BLUR_STOCK) {
                                    XposedHelpers.setBooleanField(lt, "Y", false); // MBlur = 0
                                }
                                if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) {
                                    XposedHelpers.setBooleanField(lt, "u", false); // isDyBlur = 0
                                }
                            } catch (Throwable ignored) {}
                        }
                    }
            );
            XposedBridge.log(TAG + ": Hooked SF writeToParcel (Zero-Waste GPU Blur Guard)");
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookSfWriteToParcel failed: " + t);
        }
    }
}
