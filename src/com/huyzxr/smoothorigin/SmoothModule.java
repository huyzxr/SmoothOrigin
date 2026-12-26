package com.huyzxr.smoothorigin;

import android.os.Process;

import io.github.libxposed.api.XposedModule;

/** Entry class for LSPosed. It is loaded once in the system and once in the launcher. */
public final class SmoothModule extends XposedModule {
    /** The services the engine talks to come up a few seconds after the module is loaded. */
    private static final long START_DELAY_MS = 8000;

    private Engine engine;
    private ClassLoader loader;

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        startEngine(param.getClassLoader(), START_DELAY_MS);
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (param.isFirstPackage() && Config.LAUNCHER.equals(param.getPackageName())) {
            startLauncher(param.getClassLoader());
        }
    }

    @Override
    public boolean onHotReloading(HotReloadingParam param) {
        if (engine != null) {
            engine.stop();
            engine = null;
        }
        param.setSavedInstanceState(loader);
        return true;
    }

    @Override
    public void onHotReloaded(HotReloadedParam param) {
        param.getOldHookHandles().forEach(HookHandle::unhook);
        if (param.getSavedInstanceState() instanceof ClassLoader saved) {
            if (Process.myUid() == Process.SYSTEM_UID) {
                startEngine(saved, 0);
            } else {
                startLauncher(saved);
            }
        }
    }

    private void startEngine(ClassLoader system, long delayMs) {
        loader = system;
        engine = new Engine(this, system);
        engine.start(delayMs);
    }

    private void startLauncher(ClassLoader launcher) {
        loader = launcher;
        new LauncherHooks(this, launcher).install();
    }
}
