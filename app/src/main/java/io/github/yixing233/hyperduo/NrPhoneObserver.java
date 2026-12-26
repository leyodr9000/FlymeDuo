package io.github.yixing233.hyperduo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.telephony.ServiceState;

import java.lang.reflect.Method;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedModule;

/**
 * Optional com.android.phone scope. Observe Flyme's QTI icon on the tracker thread.
 * Never replace a return value, edit a ServiceState, or issue a modem command.
 */
final class NrPhoneObserver {
    static final String PHONE = "com.android.phone";
    static final String QUERY = "io.github.yixing233.hyperduo.NR_QUERY";
    static final String REPORT = "io.github.yixing233.hyperduo.NR_ICON";
    static final String PHONE_PERMISSION = "android.permission.MODIFY_PHONE_STATE";
    static final String UI_PERMISSION = "android.permission.STATUS_BAR_SERVICE";

    private static final WeakHashMap<Handler, Integer> last = new WeakHashMap<>();
    private static boolean listening;

    private NrPhoneObserver() {}

    static void install(XposedModule module, ClassLoader loader) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        Class<?> tracker = Refl.cls("com.meizu.internal.telephony.MzServiceStateTracker", loader);
        if (tracker == null || Refl.field(tracker, "mNrIconType") == null) return;
        observe(module, Refl.methodDeep(tracker, "updateNrCaState", ServiceState.class));
        observe(module, Refl.methodDeep(tracker, "updateNrStateAndNotify"));
    }

    private static void observe(XposedModule module, Method method) {
        if (method == null) return;
        try {
            module.hook(method).setId("flymeduo-read-" + method.getName()).intercept(chain -> {
                Object result = chain.proceed();
                if (chain.getThisObject() instanceof Handler tracker) report(tracker, false);
                return result;
            });
        } catch (Throwable ignored) {
            // Optional vendor method. The SystemUI listener works independently.
        }
    }

    private static synchronized void report(Handler tracker, boolean force) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        try {
            Object phone = Refl.get(Refl.field(tracker.getClass(), "mPhone"), tracker);
            if (Refl.callByName(phone, "getServiceStateTracker") != tracker) return;
            if (!(Refl.callByName(phone, "getContext") instanceof Context context)) return;
            if (!(Refl.callByName(phone, "getSubId") instanceof Integer sub) || sub < 0) return;
            Object token = Refl.get(Refl.field(tracker.getClass(), "mNrIconType"), tracker);
            Object value = token instanceof Integer ? token : Refl.callByName(token, "get");
            int icon = value instanceof Integer i && (i == 1 || i == 2) ? i : NrDecision.UNKNOWN;
            if (!listening) {
                context.registerReceiver(new BroadcastReceiver() {
                    @Override public void onReceive(Context c, Intent intent) {
                        synchronized (NrPhoneObserver.class) {
                            for (Handler h : last.keySet()) h.post(() -> report(h, true));
                        }
                    }
                }, new IntentFilter(QUERY), UI_PERMISSION, new Handler(Looper.getMainLooper()),
                        Context.RECEIVER_EXPORTED);
                listening = true;
            }
            int state = 31 * sub + icon;
            if (!force && Integer.valueOf(state).equals(last.get(tracker))) return;
            context.sendBroadcast(new Intent(REPORT).setPackage(Prefs.SYSTEMUI_PACKAGE)
                    .putExtra("sub", sub.intValue()).putExtra("icon", icon), UI_PERMISSION);
            last.put(tracker, state);
        } catch (Throwable ignored) {
            // No telemetry is preferable to disturbing the phone process.
        }
    }
}
