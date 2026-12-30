package com.huyzxr.smoothorigin;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/**
 * The sound system has a list of the apps that may record, change its settings and so on. Android works it out anew
 * whenever anything about any app changes: sixteen permissions for every app on the phone. An app that is swiped away
 * counts as such a change, and more than once, although its permissions stay as they are. So the work gets in the way
 * of the animation that is just running.
 *
 * <p>When a permission has changed or an app was installed, Android goes on as usual. After everything else this part
 * lets a few seconds pass, so that one time is enough for all that happens until then.
 */
final class AudioPermissions implements Part {
    private static final long WAIT_MS = 5000;

    private final Field watcher;
    private final Field task;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::checkNow;

    /** Whether the list can really look different the next time. */
    private final AtomicBoolean changed = new AtomicBoolean(true);
    private final AtomicBoolean waiting = new AtomicBoolean();
    /** The thread that notices every change, and what Android has it do then. */
    private Object thread;
    private volatile Runnable original;
    private volatile int all;
    private volatile int joined;

    AudioPermissions(XposedModule module, ClassLoader system) throws ReflectiveOperationException {
        watcher = field(Class.forName("com.android.server.audio.AudioService", false, system), "mCacheWatcher");
        task = field(watcher.getType(), "mTask");
        Class<?> permissions = Class.forName("com.android.server.permission.access.permission.PermissionService"
                + "$OnPermissionFlagsChangedListener", false, system);
        Field anyPermission = field(permissions, "isPermissionFlagsChanged");
        Method newState = permissions.getDeclaredMethod("onStateMutated");
        Method newApp = Class.forName("com.android.server.audio.AudioServerPermissionProvider", false, system)
                .getDeclaredMethod("onModifyPackageState", int.class, String.class, boolean.class);
        module.hook(newState).intercept(chain -> {
            // The new permissions are in place already. Android tells everyone about them only inside this method.
            if (anyPermission.getBoolean(chain.getThisObject())) {
                changed.set(true);
            }
            return chain.proceed();
        });
        module.hook(newApp).intercept(chain -> {
            Object result = chain.proceed();
            changed.set(true);
            return result;
        });
    }

    @Override
    public State apply() throws ReflectiveOperationException {
        if (thread == null) {
            Object service = Class.forName("android.os.ServiceManager").getMethod("getService", String.class)
                    .invoke(null, "audio");
            Object found = service == null ? null : watcher.get(service);
            if (found == null) {
                return State.UNAVAILABLE;
            }
            original = (Runnable) task.get(found);
            task.set(found, (Runnable) this::onChange);
            thread = found;
        }
        return State.ACTIVE;
    }

    @Override
    public void undo() throws ReflectiveOperationException {
        if (thread != null) {
            task.set(thread, original);
            handler.removeCallbacks(check);
            original.run();
        }
    }

    @Override
    public String details() {
        return " " + joined + " of " + all + " changes joined";
    }

    /** Something about some app is different now. */
    private void onChange() {
        all++;
        if (changed.getAndSet(false)) {
            original.run();
        } else if (waiting.getAndSet(true)) {
            joined++;
        } else {
            handler.postDelayed(check, WAIT_MS);
        }
    }

    private void checkNow() {
        // From here on a change needs a check of its own.
        waiting.set(false);
        original.run();
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
