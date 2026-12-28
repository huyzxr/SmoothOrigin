package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Pair;
import android.util.SparseArray;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * An accessibility service that can look at the screen has to know where the windows are. So while something moves, the
 * system works through all windows again for every single frame, more than a hundred times a second, and locks the
 * window manager each time. Nearly all of that is for nothing: Android tells the service about a movement when it is
 * over, or every 450 ms. While windows move, this part puts breaks of a tenth of a second in between.
 *
 * <p>The end of a movement is never missed, and whoever asks for the windows still gets the newest ones.
 */
final class WindowReports implements Part {
    private static final String WINDOW_MANAGER = "com.android.server.wm.";
    private static final String KEEPER = WINDOW_MANAGER + "AccessibilityWindowsPopulator";
    /** Reports closer together than this belong to a movement. */
    private static final long MOVING_MS = 40;
    private static final long BREAK_MS = 100;

    private final Method listen;
    private final Method stopListening;
    private final Method process;
    private final Method isNoZoom;
    private final Field wanted;
    private final Field lock;
    private final Field messages;
    private final Field zoom;
    private final Field zoomBefore;
    private final Field controllers;
    private final Field keepers;
    private final Field managers;
    private final Field managerLock;
    private final int nothingMoves;
    private final HandlerThread thread = new HandlerThread("SmoothOrigin windows");
    private final Handler handler;
    private final Runnable endOfBreak = this::endBreak;
    /** Reports have to be processed one after the other. Nobody may wait for this with the window manager locked. */
    private final Object order = new Object();

    private volatile Object keeper;
    private volatile boolean onBreak;
    private volatile boolean stopped;
    private volatile boolean failed;
    private long lastReport = -MOVING_MS;
    private int reports;
    private int breaks;

    WindowReports(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        Class<?> keeperClass = Class.forName(KEEPER, false, system);
        Class<?> controller = Class.forName(WINDOW_MANAGER + "AccessibilityController", false, system);
        Class<?> manager = Class.forName(WINDOW_MANAGER + "WindowManagerService", false, system);
        listen = keeperClass.getMethod("register");
        stopListening = keeperClass.getMethod("unregister");
        Method onReport = null;
        Method onReportInternal = null;
        for (Method method : keeperClass.getDeclaredMethods()) {
            switch (method.getName()) {
                case "onWindowInfosChanged" -> onReport = method;
                case "onWindowInfosChangedInternal" -> onReportInternal = method;
                default -> { }
            }
        }
        if (onReport == null || onReportInternal == null) {
            throw new NoSuchMethodException(KEEPER + " works differently here");
        }
        process = onReportInternal;
        process.setAccessible(true);
        isNoZoom = Class.forName("android.view.MagnificationSpec").getMethod("isNop");
        wanted = field(keeperClass, "mWindowsNotificationEnabled");
        lock = field(keeperClass, "mLock");
        messages = field(keeperClass, "mHandler");
        zoom = field(keeperClass, "mCurrentMagnificationSpec");
        zoomBefore = field(keeperClass, "mPreviousMagnificationSpec");
        controllers = field(manager, "mAccessibilityController");
        keepers = field(controller, "mAccessibilityWindowsPopulator");
        managers = field(controller, "mService");
        managerLock = field(manager, "mGlobalLock");
        nothingMoves = field(Class.forName(KEEPER + "$MyHandler", false, system),
                "MESSAGE_NOTIFY_WINDOWS_CHANGED_BY_UI_STABLE").getInt(null);
        Method look = controller.getDeclaredMethod("performComputeChangedWindowsNot", int.class, boolean.class);
        thread.start();
        handler = new Handler(thread.getLooper());
        module.hook(onReport).intercept(chain -> orAsBefore(chain, this::report));
        module.hook(look).intercept(chain -> orAsBefore(chain, this::beforeLook));
    }

    /** After an error the framework goes on without the hook, and there are no more breaks. */
    private Object orAsBefore(XposedInterface.Chain chain, XposedInterface.Hooker hook) throws Throwable {
        try {
            return hook.intercept(chain);
        } catch (Throwable t) {
            failed = true;
            throw t;
        }
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        if (failed) {
            return State.UNAVAILABLE;
        }
        Object manager = Class.forName("android.os.ServiceManager").getMethod("getService", String.class)
                .invoke(null, "window");
        if (manager == null) {
            return State.NOT_NEEDED; // The phone is still starting.
        }
        keeper = keepers.get(controllers.get(manager));
        return isWanted() ? State.ACTIVE : State.NOT_NEEDED;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        stopped = true;
        synchronized (order) {
            if (onBreak) {
                listenAgain();
            }
        }
        thread.quitSafely();
    }

    @Override
    public String details() {
        synchronized (order) {
            return " " + reports + " reports, " + breaks + " breaks";
        }
    }

    /** The compositor says where all windows are. Android always handles the first report of a movement at once. */
    private Object report(XposedInterface.Chain chain) throws Throwable {
        synchronized (order) {
            Object result = chain.proceed();
            long now = SystemClock.uptimeMillis();
            boolean moving = now - lastReport < MOVING_MS;
            lastReport = now;
            reports++;
            if (moving && !stopped && !failed) {
                keeper = chain.getThisObject();
                if (!isZoomed()) {
                    startBreak();
                }
            }
            return result;
        }
    }

    /**
     * Stops listening. The input system of the same process listens too, so the compositor does not even notice, and
     * the newest report stays at hand.
     */
    private void startBreak() throws ReflectiveOperationException {
        onBreak = true;
        breaks++;
        handler.removeCallbacks(endOfBreak);
        handler.postDelayed(endOfBreak, BREAK_MS);
        stopListening.invoke(keeper);
        // Without reports it looks to Android as if nothing moved any more.
        ((Handler) messages.get(keeper)).removeMessages(nothingMoves);
    }

    private void endBreak() {
        // An error here would take the system down.
        try {
            synchronized (order) {
                if (onBreak) {
                    listenAgain();
                }
            }
        } catch (Throwable t) {
            failed = true;
        }
    }

    /** Listens again and handles the newest report, which may have come during the break. */
    private void listenAgain() throws ReflectiveOperationException {
        onBreak = false;
        lastReport = SystemClock.uptimeMillis(); // If the next one follows soon, the movement goes on.
        handler.removeCallbacks(endOfBreak);
        if (!isWanted()) {
            return; // The service has gone.
        }
        Pair<?, ?> newest = (Pair<?, ?>) listen.invoke(keeper);
        if (isWanted()) {
            process.invoke(keeper, newest.first, newest.second);
        } else {
            stopListening.invoke(keeper); // It has gone in this moment.
        }
    }

    /** Somebody needs the windows right now, for example because one has just opened. */
    private Object beforeLook(XposedInterface.Chain chain) throws Throwable {
        boolean asked = (boolean) chain.getArg(1);
        if (onBreak && asked && !Thread.holdsLock(managerLock.get(managers.get(chain.getThisObject())))) {
            synchronized (order) {
                if (onBreak) {
                    listenAgain();
                }
            }
        }
        return chain.proceed();
    }

    private boolean isWanted() throws ReflectiveOperationException {
        synchronized (lock.get(keeper)) {
            return wanted.getBoolean(keeper);
        }
    }

    /** Magnification compares each report with the zoom of that moment, so it needs all of them. */
    private boolean isZoomed() throws ReflectiveOperationException {
        synchronized (lock.get(keeper)) {
            for (Field field : new Field[] {zoom, zoomBefore}) {
                SparseArray<?> displays = (SparseArray<?>) field.get(keeper);
                for (int i = 0; i < displays.size(); i++) {
                    if (!(boolean) isNoZoom.invoke(displays.valueAt(i))) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
