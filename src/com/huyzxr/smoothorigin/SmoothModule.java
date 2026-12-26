package com.huyzxr.smoothorigin;

import android.os.Process;

import io.github.libxposed.api.XposedModule;

/** Entry class for LSPosed. The only scope is the system itself. */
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
        // 3.1.0 also ran in the launcher. An update that reaches it there only takes its hooks away.
        if (Process.myUid() == Process.SYSTEM_UID && param.getSavedInstanceState() instanceof ClassLoader saved) {
            startEngine(saved, 0);
        }
    }

    private void startEngine(ClassLoader system, long delayMs) {
        loader = system;
        engine = new Engine(this, system);
        engine.start(delayMs);
    }
}
