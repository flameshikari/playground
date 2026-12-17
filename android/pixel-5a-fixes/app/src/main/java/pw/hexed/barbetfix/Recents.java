package pw.hexed.barbetfix;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import static de.robv.android.xposed.XposedHelpers.*;

final class Recents {
    private static final long STALL_MS = 6000;

    static void install(ClassLoader loader) {
        Class<?> helper = findClass("com.android.quickstep.OverviewCommandHelper", loader);
        Class<?> command = findClass(helper.getName() + "$CommandInfo", loader);
        Field queueField = findField(helper, "mPendingCommands");
        Field type = findField(command, "type");
        Field waiting = findField(helper, "mWaitForToggleCommandComplete");
        Field manager = findField(helper, "mTaskAnimationManager");
        Method running = findMethodExact(manager.getType(), "isRecentsAnimationRunning");
        Method advance = findMethodExact(helper, "scheduleNextTask", command);
        Method taskLaunched = findMethodExact(helper, "lambda$launchTask$1", command);
        Method execute = findMethodExact(helper, "executeCommand", command);
        Method add = findMethodExact(helper, "addCommand", int.class);
        int toggle = getStaticIntField(helper, "TYPE_TOGGLE");
        Handler main = new Handler(Looper.getMainLooper());
        WeakHashMap<Object, Long> started = new WeakHashMap<>();
        Set<Object> retired = Collections.newSetFromMap(new WeakHashMap<>());

        // Measure from execution, since a queued command may have waited behind another.
        XposedBridge.hookMethod(execute, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                if (type.getInt(p.args[0]) == toggle) started.put(p.args[0], SystemClock.uptimeMillis());
            }
        });
        XposedBridge.hookMethod(taskLaunched, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                // A late launch callback also clears the wait flag of the current command.
                if (retired.contains(p.args[0])) p.setResult(null);
            }
        });
        XposedBridge.hookMethod(add, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                if ((int) p.args[0] != toggle) return;
                Object owner = p.thisObject;
                // This public entry point checks queue capacity before dispatch to main.
                // Run the check and the original enqueue together on the queue's owner thread.
                if (Looper.myLooper() != main.getLooper()) {
                    if (main.post(() -> {
                        try {
                            add.invoke(owner, toggle);
                        } catch (ReflectiveOperationException e) {
                            Log.e(PixelFixes.TAG, "Could not dispatch Recents toggle", e);
                        }
                    })) p.setResult(null);
                    return;
                }
                List<?> queue = (List<?>) queueField.get(owner);
                if (queue.isEmpty()) return;
                Object head = queue.get(0);
                Long since = started.get(head);
                if (since == null || SystemClock.uptimeMillis() - since < STALL_MS) return;
                if ((boolean) running.invoke(manager.get(owner))) return;

                int depth = queue.size();
                boolean wasWaiting = waiting.getBoolean(owner);
                // Discard buffered button presses, preserving HOME and other commands.
                for (int i = depth - 1; i > 0; i--) {
                    if (type.getInt(queue.get(i)) == toggle) queue.remove(i);
                }
                retired.add(head);
                waiting.setBoolean(owner, false);
                advance.invoke(owner, head); // Quickstep checks head identity before removal.
                Log.i(PixelFixes.TAG, "Recovered stalled Recents toggle: depth=" + depth
                        + ", launchWait=" + wasWaiting);
                // The original addCommand processes this fresh press.
            }
        });
    }
}
