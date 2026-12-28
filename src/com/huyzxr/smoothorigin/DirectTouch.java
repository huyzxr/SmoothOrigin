package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.SparseArray;
import android.view.InputEvent;
import android.view.MotionEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * A touch normally goes straight from the panel to the app. But as soon as an accessibility service may perform
 * gestures, Android sends every touch over the main thread of the system first, and it comes late whenever that thread
 * is busy. Only the gestures of the service need this detour, and Android can wait for it: it has to when such a
 * service has just started. So this part takes the detour away, and brings it back when a gesture really comes.
 *
 * <p>TalkBack, magnification and everything else that has to see each touch keep the detour.
 */
final class DirectTouch implements Part {
    private static final String ACCESSIBILITY = "com.android.server.accessibility.";
    /** Android notes all reasons for the detour in one number. This is the one for performing gestures. */
    private static final int GESTURES = 16;
    /** The detour stays this long after a gesture, because more of them usually follow. */
    private static final long KEEP_MS = 10_000;
    /** Android forgets a touch in progress when it switches, so the screen has to be left alone for a moment first. */
    private static final long UNTOUCHED_MS = 2000;

    private final Method update;
    private final Method updateSoon;
    private final Method askServices;
    private final Method currentUser;
    private final Field lock;
    private final Field detour;
    private final Field performers;
    private final Field wanted;
    private final Field reasons;
    private final Field openGesture;
    private final Field unfinished;
    private final Method size;
    private final Field filterInUse;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable check = this::removeWhenQuiet;

    private volatile Object accessibility;
    private volatile Object input;
    private volatile long lastGesture = -KEEP_MS;
    private volatile long lastTouch = -UNTOUCHED_MS;
    private volatile boolean fingerDown;
    private volatile boolean removed;
    private volatile boolean stopped;
    private volatile boolean failed;
    private volatile int returns;

    DirectTouch(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        Class<?> service = Class.forName(ACCESSIBILITY + "AccessibilityManagerService", false, system);
        Class<?> user = Class.forName(ACCESSIBILITY + "AccessibilityUserState", false, system);
        Class<?> filter = Class.forName(ACCESSIBILITY + "AccessibilityInputFilter", false, system);
        Class<?> performer = Class.forName(ACCESSIBILITY + "MotionEventInjector", false, system);
        update = method(service, "updateInputFilter", user);
        updateSoon = method(service, "scheduleUpdateInputFilter", user);
        askServices = method(service, "updatePerformGesturesLocked", user);
        currentUser = method(service, "getCurrentUserStateLocked");
        lock = field(service, "mLock");
        detour = field(service, "mInputFilter");
        performers = field(service, "mMotionEventInjectors");
        wanted = field(user, "mIsPerformGesturesEnabled");
        reasons = field(filter, "mEnabledFeatures");
        openGesture = field(performer, "mOpenTouchGestureInProgress");
        unfinished = field(performer, "mSequencesInProgress");
        size = unfinished.getType().getMethod("size");
        filterInUse = field(Class.forName("com.android.server.input.InputManagerService", false, system), "mInputFilter");
        Method beforeGesture = method(service, "getMotionEventInjectorForDisplayLocked", int.class);
        Method onDetour = method(filter, "onInputEvent", InputEvent.class, int.class);
        module.hook(update).intercept(chain -> orAsBefore(chain, this::decide));
        module.hook(beforeGesture).intercept(chain -> orAsBefore(chain, this::bringBack));
        module.hook(onDetour).intercept(chain -> orAsBefore(chain, this::watchFinger));
    }

    /** After an error the framework goes on without the hook, and the next check gives everything back to Android. */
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
        accessibility = service("accessibility");
        input = service("input");
        if (accessibility == null || input == null) {
            return State.NOT_NEEDED; // The phone is still starting.
        }
        if (failed) {
            if (removed && reasons() == 0) {
                giveBack();
            }
            return State.UNAVAILABLE;
        }
        boolean there = reasons() == GESTURES;
        if (there && !main.hasCallbacks(check)) {
            checkSoon();
        }
        return removed || there ? State.ACTIVE : State.NOT_NEEDED;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        stopped = true;
        main.removeCallbacks(check);
        if (accessibility != null) {
            giveBack();
        }
    }

    /** Lets Android decide about the detour once more. Meanwhile this part keeps out of it. */
    private void giveBack() throws ReflectiveOperationException {
        synchronized (lock.get(accessibility)) {
            Object user = currentUser.invoke(accessibility);
            askServices.invoke(accessibility, user);
            updateSoon.invoke(accessibility, user);
        }
    }

    @Override
    public String details() {
        return (removed ? " direct, " : " detour, ") + returns + " returns";
    }

    /** Android decides about the detour whenever something about accessibility has changed. On the main thread. */
    private Object decide(XposedInterface.Chain chain) throws Throwable {
        accessibility = chain.getThisObject();
        Object user = chain.getArg(0);
        if (isQuiet() && hideGestures(user)) {
            Object result = chain.proceed();
            removed = reasons() == 0;
            if (removed) {
                return result;
            }
        }
        // Without this part, or with another reason for the detour, everything is as Android wants it.
        synchronized (lock.get(accessibility)) {
            askServices.invoke(accessibility, user);
        }
        Object result = chain.proceed();
        removed = false;
        if (reasons() == GESTURES) {
            checkSoon();
        }
        return result;
    }

    /** A service is about to perform a gesture. Android holds its lock and waits here for up to a second. */
    private Object bringBack(XposedInterface.Chain chain) throws Throwable {
        accessibility = chain.getThisObject();
        boolean missing = performers.get(accessibility) == null;
        if (missing && main.getLooper().isCurrentThread()) {
            // Only this thread can bring the detour back, so waiting here would block the system for nothing.
            // The long screenshot of OriginOS asks this way, and can do without an answer.
            return null;
        }
        lastGesture = SystemClock.uptimeMillis();
        if (missing && !stopped && input != null) {
            Object inUse = filterInUse.get(input);
            if (inUse == null || inUse == detour.get(accessibility)) {
                returns++;
                updateSoon.invoke(accessibility, currentUser.invoke(accessibility));
            }
        }
        return chain.proceed();
    }

    /** Every touch that takes the detour comes by here. A finger that rests on the screen says nothing until it leaves. */
    private Object watchFinger(XposedInterface.Chain chain) throws Throwable {
        if (chain.getArg(0) instanceof MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                fingerDown = true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                fingerDown = false;
            }
            lastTouch = SystemClock.uptimeMillis();
        }
        return chain.proceed();
    }

    private void checkSoon() {
        main.removeCallbacks(check);
        if (!stopped) {
            main.postDelayed(check, UNTOUCHED_MS);
        }
    }

    private void removeWhenQuiet() {
        // An error here must never reach the main thread of the system.
        try {
            if (failed || reasons() != GESTURES) {
                return;
            }
            if (!isQuiet()) {
                checkSoon();
                return;
            }
            Object user;
            synchronized (lock.get(accessibility)) {
                user = currentUser.invoke(accessibility);
            }
            update.invoke(accessibility, user);
        } catch (Throwable t) {
            failed = true;
        }
    }

    /** Whether the detour can go, or stay away, without disturbing a gesture or a touch. */
    private boolean isQuiet() throws ReflectiveOperationException {
        long now = SystemClock.uptimeMillis();
        if (stopped || failed || input == null || now - lastGesture < KEEP_MS) {
            return false;
        }
        int why = reasons();
        if (why != GESTURES) {
            return why == 0;
        }
        // OriginOS can put a filter of its own in the same place, and that one has to stay.
        return !fingerDown && now - lastTouch >= UNTOUCHED_MS && !isPerforming()
                && filterInUse.get(input) == detour.get(accessibility);
    }

    /** A gesture may take a minute, or leave its finger on the screen for the next one. */
    private boolean isPerforming() throws ReflectiveOperationException {
        SparseArray<?> displays = (SparseArray<?>) performers.get(accessibility);
        for (int i = 0; displays != null && i < displays.size(); i++) {
            Object performer = displays.valueAt(i);
            if (openGesture.getBoolean(performer) || (int) size.invoke(unfinished.get(performer)) > 0) {
                return true;
            }
        }
        return false;
    }

    /** Tells Android that no service performs gestures. False when that is true anyway. */
    private boolean hideGestures(Object user) throws ReflectiveOperationException {
        synchronized (lock.get(accessibility)) {
            askServices.invoke(accessibility, user);
            boolean found = wanted.getBoolean(user);
            wanted.setBoolean(user, false);
            return found;
        }
    }

    /** Why the detour is there at the moment, or 0 without one. */
    private int reasons() throws ReflectiveOperationException {
        Object filter = detour.get(accessibility);
        return filter == null ? 0 : reasons.getInt(filter);
    }

    private static Object service(String name) throws ReflectiveOperationException {
        return Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
    }

    private static Method method(Class<?> owner, String name, Class<?>... types) throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
