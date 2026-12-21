package com.huyzxr.smoothorigin;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.util.Log;
import android.view.SurfaceControl;
import android.view.Window;
import android.view.animation.PathInterpolator;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/**
 * SmoothOrigin — Modern libxposed API 102 module for OriginOS 6 (com.bbk.launcher2).
 */
public final class SmoothOriginHook extends XposedModule {
    private static final String TAG = "SmoothOrigin";
    private static final String LAUNCHER_PKG = "com.bbk.launcher2";

    private static final SmoothOriginConfig sConfig = new SmoothOriginConfig();
    private static final AtomicBoolean sHooksInstalled = new AtomicBoolean(false);
    private static final AtomicBoolean sReceiverRegistered = new AtomicBoolean(false);
    private static final ConcurrentHashMap<String, Field> sFieldCache = new ConcurrentHashMap<>();

    // Keep strong references because RemotePreferences stores listeners in a WeakHashMap
    private static volatile SharedPreferences sRemotePrefs = null;
    private static volatile SharedPreferences.OnSharedPreferenceChangeListener sPrefListener = null;

    private static volatile long sLastTransitionMs = 0L;
    private static volatile long sLastVPerfBoostMs = 0L;
    private static volatile long sBoostWindowStartMs = 0L;
    private static volatile int sBoostWindowCount = 0;
    private static volatile boolean sInBurst = false;
    private static volatile Object sVPerfProxyInstance = null;
    private static volatile Method sVPerfBoostAsync = null;

    private static final long BURST_WINDOW_MS = 1400L;

    // Silky ease-out interpolator for alpha/fade blending
    private static final PathInterpolator SMOOTH_ALPHA_INTERPOLATOR =
            new PathInterpolator(0.20f, 0.0f, 0.0f, 1.0f);

    public SmoothOriginHook() {
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!LAUNCHER_PKG.equals(param.getPackageName())) {
            return;
        }
        if (!sHooksInstalled.compareAndSet(false, true)) {
            return;
        }

        final ClassLoader cl = param.getClassLoader();
        initRemotePrefs(cl);
        logI("Hooking " + LAUNCHER_PKG + " (SmoothOrigin 120Hz v2.2.0 · libxposed API " + getApiVersion() + ")");

        hookApplicationForLiveReload(cl);
        hookParamProvider(cl);
        hookSurfaceFlingerTransitions(cl);
        hookRectFSpringAnim(cl);
        hookAnimationArgProvider(cl);
        hookDragLayerScale(cl);
        hookRefreshRateNoDowngrade(cl);
        hookDeferFrameCount(cl);
        hookMotionBlurAndGpuRelief(cl);
        initVPerfLaunchBooster(cl);
    }

    private void logI(String msg) {
        try {
            log(Log.INFO, TAG, msg);
        } catch (Throwable ignored) {}
    }

    private void logW(String msg, Throwable t) {
        try {
            log(Log.WARN, TAG, msg, t);
        } catch (Throwable ignored) {}
    }

    private void initRemotePrefs(final ClassLoader cl) {
        try {
            SharedPreferences rp = getRemotePreferences(SmoothOriginConfig.PREFS_NAME);
            sRemotePrefs = rp;
            sConfig.loadFromPrefs(rp);
            SharedPreferences.OnSharedPreferenceChangeListener listener = (prefs, key) -> {
                sConfig.loadFromPrefs(prefs);
                refreshLauncherParamCache(cl);
            };
            sPrefListener = listener;
            rp.registerOnSharedPreferenceChangeListener(listener);
            logI("Connected RemotePreferences (" + SmoothOriginConfig.PREFS_NAME + ")");
        } catch (Throwable t) {
            logW("initRemotePrefs note", t);
        }
    }

    // Zero disk I/O on the 120Hz animation hot path; live updates arrive via RemotePreferences & Broadcast
    private static SmoothOriginConfig getConfig() {
        return sConfig;
    }

    private void initVPerfLaunchBooster(ClassLoader cl) {
        try {
            Class<?> proxyCls = findClass(cl, "com.android.quickstep.perf.QuickstepVPerfProxy");
            Method getInst = findMethod(proxyCls, "getInstance");
            Object inst = getInst.invoke(null);
            Method boostM = findMethod(proxyCls, "boostAsync", int.class);
            sVPerfProxyInstance = inst;
            sVPerfBoostAsync = boostM;
            logI("Wired QuickstepVPerfProxy.boostAsync() (Early App-Launch Boost)");
        } catch (Throwable t) {
            logW("initVPerfLaunchBooster note", t);
        }
    }

    private static boolean isBurstNow() {
        long now = android.os.SystemClock.uptimeMillis();
        return sInBurst && (now - sLastTransitionMs) < BURST_WINDOW_MS;
    }

    private static boolean recordTransitionAndCheckBurst() {
        long now = android.os.SystemClock.uptimeMillis();
        boolean burst = (sLastTransitionMs > 0L) && ((now - sLastTransitionMs) < BURST_WINDOW_MS);
        sLastTransitionMs = now;
        sInBurst = burst;
        return burst;
    }

    private static void triggerEarlyLaunchBoostIfAllowed(SmoothOriginConfig cfg) {
        if (!cfg.enabled || !cfg.vperfBoost) return;
        Object inst = sVPerfProxyInstance;
        Method m = sVPerfBoostAsync;
        if (inst == null || m == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        // Reset 5-second thermal window counter
        if (now - sBoostWindowStartMs > 5000L) {
            sBoostWindowStartMs = now;
            sBoostWindowCount = 0;
        }
        // Smart cooldown: 380ms during rapid multi-app switches so App 2 & App 3 stay silky,
        // automatically relaxing to 800ms if > 5 boosts occur inside 5s to prevent heat buildup.
        long minCooldown = (sBoostWindowCount >= 5) ? 800L : 380L;
        if (now - sLastVPerfBoostMs < minCooldown) return;
        sLastVPerfBoostMs = now;
        sBoostWindowCount++;
        try {
            m.invoke(inst, 500);
        } catch (Throwable ignored) {}
    }

    private void hookApplicationForLiveReload(final ClassLoader cl) {
        try {
            Method onCreate = findMethod(Application.class, "onCreate");
            hook(onCreate).intercept(chain -> {
                Object res = chain.proceed();
                if (sReceiverRegistered.compareAndSet(false, true)) {
                    try {
                        Application app = (Application) chain.getThisObject();
                        BroadcastReceiver receiver = new BroadcastReceiver() {
                            @Override
                            public void onReceive(Context context, Intent intent) {
                                if (intent == null || !SmoothOriginConfig.ACTION_RELOAD.equals(intent.getAction())) {
                                    return;
                                }
                                sConfig.readFromIntent(intent);
                                if (sConfig.debugLog) {
                                    logI("Live reload: enabled=" + sConfig.enabled
                                            + " keepStock=" + sConfig.keepStockAnim
                                            + " burstGuard=" + sConfig.burstGuard
                                            + " vperf=" + sConfig.vperfBoost
                                            + " lowLat=" + sConfig.lowLatency
                                            + " speed=" + sConfig.speedScale
                                            + " bounce=" + sConfig.bounceOffset
                                            + " wpZoom=" + sConfig.wallpaperZoom
                                            + " fastSettle=" + sConfig.fastSettle
                                            + " softOpen=" + sConfig.softOpen
                                            + " blur=" + sConfig.blurMode);
                                }
                                refreshLauncherParamCache(cl);
                            }
                        };
                        IntentFilter filter = new IntentFilter(SmoothOriginConfig.ACTION_RELOAD);
                        if (Build.VERSION.SDK_INT >= 33) {
                            app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                        } else {
                            app.registerReceiver(receiver, filter);
                        }
                    } catch (Throwable t) {
                        logW("registerReceiver failed", t);
                    }
                }
                return res;
            });
        } catch (Throwable t) {
            logW("hookApplicationForLiveReload failed", t);
        }
    }

    private void refreshLauncherParamCache(ClassLoader cl) {
        try {
            Class<?> kaClass = findClass(cl, "k.a");
            Method getInst = findMethod(kaClass, "c");
            Object kaInstance = getInst.invoke(null);
            if (kaInstance != null) {
                int curType = getIntField(kaInstance, "b");
                Method reload = findMethod(kaClass, "k", int.class);
                reload.invoke(kaInstance, curType);
            }
        } catch (Throwable t) {
            if (sConfig.debugLog) {
                logW("refreshLauncherParamCache note", t);
            }
        }
    }

    /**
     * Hook 1: Intercept OriginOS 6 AnimParamProvider (l.a) property readers.
     */
    private void hookParamProvider(ClassLoader cl) {
        try {
            Class<?> laClass = findClass(cl, "l.a");

            Method mFloat = findMethod(laClass, "v", String.class, float.class);
            hook(mFloat).intercept(chain -> {
                Object res = chain.proceed();
                SmoothOriginConfig cfg = getConfig();
                if (!cfg.enabled || cfg.keepStockAnim) return res;
                String key = (String) chain.getArg(0);
                if (key == null || !(res instanceof Float)) return res;
                Float mapped = mapFloatParam(cfg, key, (Float) res);
                return mapped != null ? mapped : res;
            });

            Method mLong = findMethod(laClass, "v0", String.class, long.class);
            hook(mLong).intercept(chain -> {
                Object res = chain.proceed();
                SmoothOriginConfig cfg = getConfig();
                if (!cfg.enabled || cfg.keepStockAnim) return res;
                String key = (String) chain.getArg(0);
                if (key == null) return res;
                Long mapped = mapLongParam(cfg, key);
                return mapped != null ? mapped : res;
            });

            logI("Hooked l.a (AnimParamProvider)");
        } catch (Throwable t) {
            logW("hookParamProvider failed", t);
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
     */
    private void hookSurfaceFlingerTransitions(ClassLoader cl) {
        Hooker sfHooker = chain -> {
            SmoothOriginConfig cfg = getConfig();
            if (cfg.enabled) {
                Object cObj = null;
                for (Object arg : chain.getArgs()) {
                    if (arg != null && "apptransition.c".equals(arg.getClass().getName())) {
                        cObj = arg;
                        break;
                    }
                }
                if (cObj != null) {
                    Object thiz = chain.getThisObject();
                    String src = thiz != null ? thiz.getClass().getSimpleName() : "SF";
                    patchTransitionConfig(cfg, cObj, src);
                }
            }
            return chain.proceed();
        };

        try {
            Class<?> cClass = findClass(cl, "apptransition.c");
            Class<?> aClass = findClass(cl, "apptransition.a");

            Constructor<?> wtCtor = findConstructor(findClass(cl, "apptransition.sfanim.WindowTransition"), int.class, cClass);
            Constructor<?> ltCtor = findConstructor(findClass(cl, "apptransition.sfanim.LauncherAppTransition2"), int.class, aClass, cClass);
            Constructor<?> nlCtor = findConstructor(findClass(cl, "n.l"), cClass);

            hook(wtCtor).intercept(sfHooker);
            hook(ltCtor).intercept(sfHooker);
            hook(nlCtor).intercept(sfHooker);
            logI("Hooked SF transitions (WindowTransition, LauncherAppTransition2, n.l)");
        } catch (Throwable t) {
            logW("hookSurfaceFlingerTransitions failed", t);
        }
    }

    private void patchTransitionConfig(SmoothOriginConfig cfg, Object cObj, String source) {
        try {
            RectF startRect = (RectF) getObjectField(cObj, "d");
            RectF targetRect = (RectF) getObjectField(cObj, "e");
            float[] r = (float[]) getObjectField(cObj, "r");
            if (r == null || r.length < 12) return;

            boolean isOpen;
            if (startRect != null && targetRect != null) {
                float startArea = Math.abs(startRect.width() * startRect.height());
                float targetArea = Math.abs(targetRect.width() * targetRect.height());
                if (Math.abs(targetArea - startArea) > 100f) {
                    isOpen = targetArea > startArea;
                } else {
                    isOpen = getBooleanField(cObj, "c");
                }
            } else {
                isOpen = getBooleanField(cObj, "c");
            }

            // Record transition timing for Adaptive Multi-App Burst detection
            boolean isRapidBurst = recordTransitionAndCheckBurst();

            // Trigger early native VPerf CPU/GPU/RenderThread boost on app OPEN (works in BOTH Stock & Custom mode)
            if (isOpen) {
                triggerEarlyLaunchBoostIfAllowed(cfg);
            }

            // Stock-Preserving Smooth Mode:
            // - Normal use: 100% stock springs, alpha, blur & tails untouched!
            // - Adaptive Burst Guard (when enabled): release invisible <1.5px close tail & <2.2px rapid-burst tail
            //   so consecutive app transitions never collide on SurfaceFlinger, while keeping 100% stock spring shape.
            if (cfg.keepStockAnim) {
                if (cfg.burstGuard && r.length >= 18) {
                    if (isRapidBurst) {
                        r[12] = Math.max(r[12], 2.2f);
                        r[13] = Math.max(r[13], 2.2f);
                        r[14] = Math.max(r[14], 2.2f);
                        r[15] = Math.max(r[15], 0.016f);
                        r[16] = Math.max(r[16], 0.025f);
                        r[17] = Math.max(r[17], 1.5f);
                    } else if (!isOpen) {
                        // <1.5px (<0.08mm) invisible sub-pixel close tail: visually 100% stock,
                        // frees SF layers ~60-90ms sooner when immediately opening the next app.
                        r[12] = Math.max(r[12], 1.5f);
                        r[13] = Math.max(r[13], 1.5f);
                        r[14] = Math.max(r[14], 1.5f);
                    }
                }
                if (cfg.debugLog) {
                    logI("SF " + source + " [" + (isOpen ? "OPEN" : "CLOSE") + "] STOCK (burst="
                            + isRapidBurst + ", guard=" + cfg.burstGuard + ", vperf=" + cfg.vperfBoost + ")");
                }
                return;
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

            long[] s = (long[]) getObjectField(cObj, "s");
            if (s != null && s.length >= 2) {
                s[0] = cfg.adjustDelay(isOpen ? p.openAlphaDelayMs : p.closeAlphaDelayMs);
                s[1] = cfg.adjustDelay(isOpen ? p.openHeightDelayMs : p.closeHeightDelayMs);
            }

            // Adjust OriginOS frame blur ONLY when frame blur is actually active (D > 0 or E > 0).
            float curStartBlur = getFloatField(cObj, "D");
            float curEndBlur = getFloatField(cObj, "E");
            boolean hasFrameBlur = (curStartBlur > 0.01f || curEndBlur > 0.01f);
            if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF) {
                setFloatField(cObj, "D", 0f);
                setFloatField(cObj, "E", 0f);
                if (hasFrameBlur) {
                    setFloatField(cObj, "I", 1.0f);
                    setFloatField(cObj, "J", 0f);
                    setFloatField(cObj, "K", Math.max(getFloatField(cObj, "K"), 0.5f));
                }
            } else if (cfg.blurMode == SmoothOriginConfig.BLUR_SUBTLE && hasFrameBlur) {
                if (curStartBlur > p.subtleBlurRadius) {
                    setFloatField(cObj, "D", p.subtleBlurRadius);
                }
                if (curEndBlur > p.subtleBlurRadius) {
                    setFloatField(cObj, "E", p.subtleBlurRadius);
                }
                setFloatField(cObj, "I", 1.0f);
                setFloatField(cObj, "J", cfg.adjustStiffness(520f));
                setFloatField(cObj, "K", Math.max(getFloatField(cObj, "K"), 0.5f));
            }

            if (cfg.debugLog) {
                logI("SF " + source + " [" + (isOpen ? "OPEN" : "CLOSE")
                        + "] d=(" + r[0] + "," + r[1] + "," + r[2] + "," + r[3]
                        + ") k=(" + r[6] + "," + r[7] + "," + r[8] + "," + r[9] + ")");
            }
        } catch (Throwable t) {
            if (cfg.debugLog) {
                logW("patchTransitionConfig error", t);
            }
        }
    }

    /**
     * Hook 3: RectFSpringAnim.D0() — QuickSwitch / Recents / Interrupts.
     */
    private void hookRectFSpringAnim(ClassLoader cl) {
        try {
            Method d0 = findMethod(findClass(cl, "apptransition.utils.RectFSpringAnim"), "D0");
            hook(d0).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled) {
                    Object anim = chain.getThisObject();
                    try {
                        RectF startRect = (RectF) getObjectField(anim, "j");
                        RectF targetRect = (RectF) getObjectField(anim, "k");
                        if (startRect != null && targetRect != null) {
                            boolean isRapidBurst = recordTransitionAndCheckBurst();
                            float startArea = Math.abs(startRect.width() * startRect.height());
                            float targetArea = Math.abs(targetRect.width() * targetRect.height());
                            boolean isAppSwitch = startArea > 1000f && targetArea > 1000f
                                    && Math.max(startArea, targetArea) / Math.min(startArea, targetArea) < 1.38f;
                            boolean isOpen = targetArea >= startArea;

                            if (isAppSwitch || isOpen) {
                                triggerEarlyLaunchBoostIfAllowed(cfg);
                            }

                            if (cfg.keepStockAnim) {
                                // Preserve 100% stock QuickSwitch/Recents spring curves; only trim invisible sub-pixel tail
                                if (cfg.burstGuard) {
                                    float posMin = isRapidBurst ? 2.4f : (isAppSwitch ? 2.0f : 1.5f);
                                    setFloatField(anim, "Y", Math.max(getFloatField(anim, "Y"), posMin));
                                    setFloatField(anim, "Z", Math.max(getFloatField(anim, "Z"), posMin));
                                    setFloatField(anim, "a0", Math.max(getFloatField(anim, "a0"), posMin));
                                    if (isRapidBurst) {
                                        setFloatField(anim, "b0", Math.max(getFloatField(anim, "b0"), 0.015f));
                                        setFloatField(anim, "d0", Math.max(getFloatField(anim, "d0"), 1.4f));
                                        setFloatField(anim, "e0", Math.max(getFloatField(anim, "e0"), 0.025f));
                                    }
                                }
                            } else {
                                SmoothOriginConfig.Profile p = cfg.getProfile();
                                float[] d;
                                float[] k;

                                if (isAppSwitch) {
                                    float swD = cfg.adjustDamping(Math.max(0.93f, p.openDamping[0]), false);
                                    float swK = cfg.adjustStiffness(Math.max(460f, p.openStiffness[0] * 1.12f));
                                    d = new float[]{swD, swD, swD, swD, 1.00f, swD};
                                    k = new float[]{swK, swK, swK, swK * 1.05f, cfg.adjustStiffness(900f), swK};
                                } else if (isOpen) {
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

                                setFloatField(anim, "G", d[0]);
                                setFloatField(anim, "H", d[1]);
                                setFloatField(anim, "I", d[2]);
                                setFloatField(anim, "J", d[3]);
                                setFloatField(anim, "K", d[5]);
                                setFloatField(anim, "L", d[4]);

                                setFloatField(anim, "M", k[0]);
                                setFloatField(anim, "N", k[1]);
                                setFloatField(anim, "O", k[2]);
                                setFloatField(anim, "P", k[3]);
                                setFloatField(anim, "Q", k[5]);
                                setFloatField(anim, "R", k[4]);

                                if (cfg.fastSettle) {
                                    float posMin = isAppSwitch ? 2.5f : 2.0f;
                                    setFloatField(anim, "Y", Math.max(getFloatField(anim, "Y"), posMin));
                                    setFloatField(anim, "Z", Math.max(getFloatField(anim, "Z"), posMin));
                                    setFloatField(anim, "a0", Math.max(getFloatField(anim, "a0"), posMin));
                                    setFloatField(anim, "b0", Math.max(getFloatField(anim, "b0"), 0.016f));
                                    setFloatField(anim, "d0", Math.max(getFloatField(anim, "d0"), 1.5f));
                                    setFloatField(anim, "e0", Math.max(getFloatField(anim, "e0"), 0.03f));
                                }

                                if (cfg.debugLog) {
                                    logI("RectFSpringAnim ["
                                            + (isAppSwitch ? "APP_SWITCH" : (isOpen ? "OPEN" : "CLOSE"))
                                            + "] d=" + d[0] + " k=" + k[0]);
                                }
                            }
                        }
                    } catch (Throwable t) {
                        if (cfg.debugLog) logW("RectFSpringAnim hook error", t);
                    }
                }
                return chain.proceed();
            });
            logI("Hooked RectFSpringAnim.D0() (QuickSwitch / Recents / Interrupt)");
        } catch (Throwable t) {
            logW("hookRectFSpringAnim failed", t);
        }
    }

    /**
     * Hook 4: Gesture swipe & icon return physics (AnimationArgProvider).
     */
    private void hookAnimationArgProvider(ClassLoader cl) {
        try {
            Method provide = findMethod(findClass(cl, "com.android.quickstep.anim.AnimationArgProvider"), "provide");
            hook(provide).intercept(chain -> {
                Object arg = chain.proceed();
                SmoothOriginConfig cfg = getConfig();
                if (!cfg.enabled || cfg.keepStockAnim || arg == null) return arg;
                try {
                    SmoothOriginConfig.Profile p = cfg.getProfile();
                    setIntField(arg, "scaleSpringStiffness", Math.round(cfg.adjustStiffness(p.argScaleStiffness)));
                    setFloatField(arg, "scaleSpringDumpingRatio", cfg.adjustDamping(p.argScaleDamping, false));
                    setIntField(arg, "returnSpringStiffnessX", Math.round(cfg.adjustStiffness(p.argReturnStiffnessX)));
                    setFloatField(arg, "returnSpringDumpingRatioX", cfg.adjustDamping(p.argReturnDampingX, false));
                    setIntField(arg, "returnSpringStiffnessY", Math.round(cfg.adjustStiffness(p.argReturnStiffnessY)));
                    setFloatField(arg, "returnSpringDumpingRatioY", cfg.adjustDamping(p.argReturnDampingY, false));
                    setFloatField(arg, "flingFrictionX", p.argFlingFriction);
                    setFloatField(arg, "flingFrictionY", p.argFlingFriction);
                    setFloatField(arg, "windowAlphaStartRatio", p.closeAlphaStartRatio);
                    setFloatField(arg, "windowAlphaEndRatio", p.closeAlphaEndRatio);
                    setObjectField(arg, "windowAlphaInterpolator", SMOOTH_ALPHA_INTERPOLATOR);
                } catch (Throwable ignored) {}
                return arg;
            });
            logI("Hooked AnimationArgProvider.provide()");
        } catch (Throwable t) {
            logW("hookAnimationArgProvider failed", t);
        }
    }

    /**
     * Hook 5: Home screen DragLayer zoom spring physics (k.a.h()) & end scale (t0.f.a(Bundle)).
     */
    private void hookDragLayerScale(ClassLoader cl) {
        try {
            Method hMethod = findMethod(findClass(cl, "k.a"), "h");
            hook(hMethod).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled && !cfg.keepStockAnim) {
                    try {
                        Object mi = getObjectField(chain.getThisObject(), "a");
                        if (mi != null) {
                            SmoothOriginConfig.Profile p = cfg.getProfile();
                            float openD = cfg.adjustDamping(p.openLauncherDamping, false);
                            float openK = cfg.adjustStiffness(p.openLauncherStiffness);
                            float closeD = cfg.adjustDamping(p.closeLauncherDamping, false);
                            float closeK = cfg.adjustStiffness(p.closeLauncherStiffness);

                            setFloatField(mi, "A1", openD);
                            setFloatField(mi, "B1", openK);
                            setFloatField(mi, "C1", openD);
                            setFloatField(mi, "D1", openK);

                            setFloatField(mi, "Q1", closeD);
                            setFloatField(mi, "R1", closeK);
                            setFloatField(mi, "S1", closeD);
                            setFloatField(mi, "T1", closeK);
                        }
                    } catch (Throwable ignored) {}
                }
                return chain.proceed();
            });
            logI("Hooked k.a.h() (DragLayer Zoom Physics)");
        } catch (Throwable t) {
            logW("hookDragLayerScale failed", t);
        }

        try {
            Method aMethod = findMethod(findClass(cl, "t0.f"), "a", Bundle.class);
            hook(aMethod).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled && !cfg.keepStockAnim) {
                    Bundle bundle = (Bundle) chain.getArg(0);
                    if (bundle != null && bundle.containsKey("DRAGLAYER_END_SCALE")) {
                        bundle.putFloat("DRAGLAYER_END_SCALE", cfg.getProfile().homeIconEndScale);
                    }
                }
                return chain.proceed();
            });
            logI("Hooked t0.f.a(Bundle) (Home Icon End Scale)");
        } catch (Throwable t) {
            logW("hookDragLayerEndScale failed", t);
        }
    }

    /**
     * Hook 6: Prevent OriginOS 6 QuickstepFpsManager / RefreshRateUtils / QuickstepFeatureManager
     * from throttling Launcher / Recents / Gestures down to 60Hz or 90Hz.
     */
    private void hookRefreshRateNoDowngrade(ClassLoader cl) {
        try {
            Method setFps = findMethod(
                    findClass(cl, "com.android.quickstep.perf.QuickstepFpsManager"),
                    "setFps", int.class, boolean.class, boolean.class);
            hook(setFps).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled) {
                    int reqFps = (Integer) chain.getArg(0);
                    if (reqFps > 0 && reqFps < 120) {
                        return Boolean.FALSE;
                    }
                }
                return chain.proceed();
            });
            logI("Hooked QuickstepFpsManager.setFps() (No 60/90Hz Downgrade)");
        } catch (Throwable t) {
            logW("hookQuickstepFpsManager failed", t);
        }

        try {
            Class<?> rrClass = findClass(cl, "com.android.quickstep.utils.RefreshRateUtils");
            hook(findMethod(rrClass, "setFps60Mode", boolean.class, boolean.class)).intercept(chain -> {
                if (getConfig().enabled && Boolean.TRUE.equals(chain.getArg(0))) {
                    return null;
                }
                return chain.proceed();
            });
            hook(findMethod(rrClass, "setFps60Mode", Window.class, boolean.class)).intercept(chain -> {
                if (getConfig().enabled && Boolean.TRUE.equals(chain.getArg(1))) {
                    return null;
                }
                return chain.proceed();
            });
            hook(findMethod(rrClass, "setFps90ModeByWindow")).intercept(chain -> {
                if (getConfig().enabled) {
                    return null;
                }
                return chain.proceed();
            });
            logI("Hooked RefreshRateUtils (Blocked 60Hz/90Hz Locks)");
        } catch (Throwable t) {
            logW("hookRefreshRateUtils failed", t);
        }

        try {
            Class<?> fmClass = findClass(cl, "com.android.quickstep.perf.QuickstepFeatureManager");
            Hooker zeroCapHooker = chain -> {
                Object res = chain.proceed();
                if (!getConfig().enabled) return res;
                if (res instanceof Integer) {
                    int fps = (Integer) res;
                    if (fps > 0 && fps < 120) {
                        return 0;
                    }
                }
                return res;
            };
            String[] fpsGetters = new String[]{"getAllFps", "getRecentsFps", "getSysUIPanelFps", "getSysUIPanelFpsForBlur"};
            for (String m : fpsGetters) {
                try {
                    hook(findMethod(fmClass, m)).intercept(zeroCapHooker);
                } catch (Throwable ignored) {}
            }
            logI("Hooked QuickstepFeatureManager FPS caps");
        } catch (Throwable t) {
            logW("hookQuickstepFeatureManager failed", t);
        }
    }

    /**
     * Hook 7: Reduce Recents/QuickSwitch gesture frame deferral from 3 frames (~25ms) to 1 frame (~8ms).
     */
    private void hookDeferFrameCount(ClassLoader cl) {
        try {
            Method getDefer = findMethod(
                    findClass(cl, "com.android.quickstep.utils.DeferFrameUtils"),
                    "getDeferFrameCount", String.class, boolean.class);
            hook(getDefer).intercept(chain -> {
                Object res = chain.proceed();
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled && (cfg.lowLatency || (!cfg.keepStockAnim && cfg.fastSettle))
                        && res instanceof Integer && (Integer) res > 1) {
                    return 1;
                }
                return res;
            });
            logI("Hooked DeferFrameUtils.getDeferFrameCount() (3 -> 1 frame)");
        } catch (Throwable t) {
            logW("hookDeferFrameCount failed", t);
        }
    }

    /**
     * Hook 8: Eliminate heavy SurfaceFlinger GPU Motion Blur (MBlur:1) & redundant Dynamic Blur (isDyBlur:1).
     */
    private void hookMotionBlurAndGpuRelief(ClassLoader cl) {
        try {
            Class<?> b3Class = findClass(cl, "apptransition.b3");
            hook(findMethod(b3Class, "f")).intercept(chain -> {
                Object res = chain.proceed();
                SmoothOriginConfig cfg = getConfig();
                if (!cfg.enabled) return res;
                boolean stripCustom = !cfg.keepStockAnim && cfg.blurMode != SmoothOriginConfig.BLUR_STOCK;
                boolean stripBurst = cfg.keepStockAnim && cfg.burstGuard && isBurstNow();
                if (stripCustom || stripBurst) {
                    return Boolean.FALSE;
                }
                return res;
            });
            hook(findMethod(b3Class, "g", SurfaceControl.Transaction.class, SurfaceControl.class, boolean.class))
                    .intercept(chain -> {
                        SmoothOriginConfig cfg = getConfig();
                        if (cfg.enabled && Boolean.TRUE.equals(chain.getArg(2))) {
                            boolean stripCustom = !cfg.keepStockAnim && cfg.blurMode != SmoothOriginConfig.BLUR_STOCK;
                            boolean stripBurst = cfg.keepStockAnim && cfg.burstGuard && isBurstNow();
                            if (stripCustom || stripBurst) {
                                return null;
                            }
                        }
                        return chain.proceed();
                    });
            logI("Hooked apptransition.b3 (Adaptive Burst & Custom MotionBlur Control)");
        } catch (Throwable t) {
            logW("hookMotionBlur failed", t);
        }

        try {
            Method wtWrite = findMethod(
                    findClass(cl, "apptransition.sfanim.WindowTransition"),
                    "writeToParcel", Parcel.class, int.class);
            hook(wtWrite).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled) {
                    Object wt = chain.getThisObject();
                    try {
                        boolean burst = isBurstNow();
                        if (cfg.keepStockAnim) {
                            if (cfg.burstGuard && burst) {
                                // Rapid multi-app burst: temporarily offload stacked GPU MBlur & dyBlur so 120Hz never hitches
                                setBooleanField(wt, "o", false); // MBlur = 0
                                setBooleanField(wt, "u", false); // isDyBlur = 0
                            } else if (getBooleanField(wt, "u")) {
                                // Normal pace: 100% stock blur intact; ONLY skip invisible 0 -> 0 GPU no-op pass
                                Object dyP = getObjectField(wt, "v");
                                if (dyP != null) {
                                    float s = getFloatField(dyP, "b");
                                    float e = getFloatField(dyP, "c");
                                    if (s <= 0.01f && e <= 0.01f) {
                                        setBooleanField(wt, "u", false);
                                    }
                                }
                            }
                        } else {
                            if (cfg.blurMode != SmoothOriginConfig.BLUR_STOCK) {
                                setBooleanField(wt, "o", false); // MBlur = 0
                            }
                            if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF || ((cfg.fastSettle || cfg.burstGuard) && burst)) {
                                setBooleanField(wt, "u", false); // isDyBlur = 0
                            } else if (getBooleanField(wt, "u")) {
                                Object dyP = getObjectField(wt, "v");
                                if (dyP != null) {
                                    float s = getFloatField(dyP, "b");
                                    float e = getFloatField(dyP, "c");
                                    if (s <= 0.01f && e <= 0.01f) {
                                        setBooleanField(wt, "u", false);
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                return chain.proceed();
            });

            Method ltWrite = findMethod(
                    findClass(cl, "apptransition.sfanim.LauncherAppTransition2"),
                    "writeToParcel", Parcel.class, int.class);
            hook(ltWrite).intercept(chain -> {
                SmoothOriginConfig cfg = getConfig();
                if (cfg.enabled) {
                    Object lt = chain.getThisObject();
                    try {
                        if (cfg.keepStockAnim) {
                            if (cfg.burstGuard && isBurstNow()) {
                                setBooleanField(lt, "Y", false); // MBlur = 0 during rapid multi-app burst
                                setBooleanField(lt, "u", false); // isDyBlur = 0 during rapid multi-app burst
                            }
                        } else {
                            if (cfg.blurMode != SmoothOriginConfig.BLUR_STOCK) {
                                setBooleanField(lt, "Y", false); // MBlur = 0
                            }
                            if (cfg.blurMode == SmoothOriginConfig.BLUR_OFF || (cfg.burstGuard && isBurstNow())) {
                                setBooleanField(lt, "u", false); // isDyBlur = 0
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                return chain.proceed();
            });
            logI("Hooked SF writeToParcel (Zero-Waste GPU Blur Guard)");
        } catch (Throwable t) {
            logW("hookSfWriteToParcel failed", t);
        }
    }

    // =========================================================
    // Cached pure-Java reflection helpers (zero legacy XposedHelpers dependency)
    // =========================================================
    private static Class<?> findClass(ClassLoader cl, String name) throws ClassNotFoundException {
        return Class.forName(name, false, cl);
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) throws NoSuchMethodException {
        Class<?> c = cls;
        while (c != null) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchMethodException(cls.getName() + "#" + name);
    }

    private static Constructor<?> findConstructor(Class<?> cls, Class<?>... params) throws NoSuchMethodException {
        Constructor<?> ctor = cls.getDeclaredConstructor(params);
        ctor.setAccessible(true);
        return ctor;
    }

    private static Field findField(Class<?> cls, String name) throws NoSuchFieldException {
        String key = cls.getName() + "#" + name;
        Field cached = sFieldCache.get(key);
        if (cached != null) return cached;
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                sFieldCache.put(key, f);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new NoSuchFieldException(key);
    }

    private static Object getObjectField(Object obj, String name) throws Exception {
        return findField(obj.getClass(), name).get(obj);
    }

    private static void setObjectField(Object obj, String name, Object val) throws Exception {
        findField(obj.getClass(), name).set(obj, val);
    }

    private static float getFloatField(Object obj, String name) throws Exception {
        return findField(obj.getClass(), name).getFloat(obj);
    }

    private static void setFloatField(Object obj, String name, float val) throws Exception {
        findField(obj.getClass(), name).setFloat(obj, val);
    }

    private static int getIntField(Object obj, String name) throws Exception {
        return findField(obj.getClass(), name).getInt(obj);
    }

    private static void setIntField(Object obj, String name, int val) throws Exception {
        findField(obj.getClass(), name).setInt(obj, val);
    }

    private static boolean getBooleanField(Object obj, String name) throws Exception {
        return findField(obj.getClass(), name).getBoolean(obj);
    }

    private static void setBooleanField(Object obj, String name, boolean val) throws Exception {
        findField(obj.getClass(), name).setBoolean(obj, val);
    }
}
