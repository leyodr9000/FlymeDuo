package io.github.yixing233.hyperduo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyDisplayInfo;
import android.telephony.TelephonyManager;

/** All state and callbacks live on the main looper. Never mix answers across subscriptions. */
@androidx.annotation.RequiresApi(31)
final class NrAdvancedPresence {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context app;
    private static NrCallback current;
    private static final int ADVANCED = advancedValue();
    private static final Runnable RETRY = NrAdvancedPresence::subscribe;

    private NrAdvancedPresence() {}

    private static int advancedValue() {
        try {
            return TelephonyDisplayInfo.class.getField("OVERRIDE_NETWORK_TYPE_NR_ADVANCED").getInt(null);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    static synchronized void start(Context context) {
        if (app != null || Build.VERSION.SDK_INT < 31) return;
        app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        MAIN.post(() -> {
            IntentFilter sims = new IntentFilter("android.intent.action.ACTION_DEFAULT_DATA_SUBSCRIPTION_CHANGED");
            sims.addAction("android.intent.action.SIM_STATE_CHANGED");
            try {
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override public void onReceive(Context c, Intent intent) {
                        subscribe();
                    }
                };
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(receiver, sims, null, MAIN, Context.RECEIVER_EXPORTED);
                } else {
                    app.registerReceiver(receiver, sims, null, MAIN);
                }
            } catch (Throwable ignored) {}
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    app.registerReceiver(new BroadcastReceiver() {
                        @Override public void onReceive(Context c, Intent intent) {
                            NrCallback cb = current;
                            if (cb == null || !cb.state.accepts(intent.getIntExtra("sub", -1), dataSub())) return;
                            cb.state.icon = intent.getIntExtra("icon", NrDecision.UNKNOWN);
                            cb.publish();
                            MAIN.removeCallbacks(cb.expire);
                            MAIN.removeCallbacks(cb.query);
                            if (cb.state.icon != NrDecision.UNKNOWN) {
                                // Renew only while a vendor observer is responding.
                                MAIN.postDelayed(cb.query, 120_000L);
                                MAIN.postDelayed(cb.expire, 135_000L);
                            }
                        }
                    }, new IntentFilter(NrPhoneObserver.REPORT),
                            NrPhoneObserver.PHONE_PERMISSION, MAIN, Context.RECEIVER_EXPORTED);
                } catch (Throwable ignored) {}
            }
            try {
                app.getContentResolver().registerContentObserver(Settings.Global.getUriFor("mz_nr_ca_enable"),
                        false, new android.database.ContentObserver(MAIN) {
                            @Override public void onChange(boolean selfChange) {
                                if (current != null) current.publish();
                            }
                        });
            } catch (Throwable ignored) {}
            subscribe();
        });
    }

    private static int dataSub() {
        try {
            return SubscriptionManager.getDefaultDataSubscriptionId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static void subscribe() {
        MAIN.removeCallbacks(RETRY);
        NrCallback old = current;
        current = null; // invalidate queued deliveries before unregistering
        if (old != null) {
            MAIN.removeCallbacks(old.expire);
            MAIN.removeCallbacks(old.query);
            try {
                old.manager.unregisterTelephonyCallback(old);
            } catch (Throwable ignored) {}
        }
        setAdvanced(false);
        int sub = dataSub();
        if (sub < 0 || sub == Integer.MAX_VALUE) return;
        try {
            TelephonyManager tm = app.getSystemService(TelephonyManager.class).createForSubscriptionId(sub);
            NrCallback cb = new NrCallback(tm, sub);
            current = cb;
            tm.registerTelephonyCallback(app.getMainExecutor(), cb);
            cb.query.run();
        } catch (Throwable ignored) {
            current = null;
            MAIN.postDelayed(RETRY, 30_000L);
        }
    }

    private static void setAdvanced(boolean advanced) {
        if (TrioState.setNrAdvanced(advanced)) {
            TrioHooks.log(TrioHooks.LOG_INFO, "data SIM NR advanced=" + advanced);
            try {
                FlymeHooks.invalidateHosts();
                FlymeHooks.syncStockTypeViews();
            } catch (Throwable ignored) {
                // A detached icon must not take down a telephony callback.
            }
        }
    }

    private static final class NrCallback extends TelephonyCallback implements
            TelephonyCallback.DisplayInfoListener, TelephonyCallback.ServiceStateListener {
        final TelephonyManager manager;
        final NrDecision state;
        final Runnable query = this::request;
        final Runnable expire = this::expireIcon;

        NrCallback(TelephonyManager tm, int sub) {
            manager = tm;
            state = new NrDecision(sub);
        }

        void request() {
            if (this != current || Build.VERSION.SDK_INT < 33) return;
            try {
                app.sendBroadcast(new Intent(NrPhoneObserver.QUERY).setPackage(NrPhoneObserver.PHONE),
                        NrPhoneObserver.PHONE_PERMISSION);
            } catch (Throwable ignored) {}
        }

        void expireIcon() {
            state.icon = NrDecision.UNKNOWN;
            publish();
        }

        @Override public void onDisplayInfoChanged(TelephonyDisplayInfo info) {
            if (this != current) return;
            state.displayAdvanced = ADVANCED >= 0 && info != null && info.getOverrideNetworkType() == ADVANCED;
            publish();
        }

        @Override public void onServiceStateChanged(ServiceState ss) {
            if (this != current) return;
            // Only cellular PS registration (domain 2, transport WWAN 1). Voice and
            // Wi-Fi calling must not qualify a missing mobile data registration.
            Object ps = Refl.callArgs(ss, "getNetworkRegistrationInfo",
                    new Class<?>[]{int.class, int.class}, new Object[]{2, 1});
            Object registered = Refl.callByName(ps, "isRegistered");
            Object tech = Refl.callByName(ps, "getAccessNetworkTechnology");
            Object nr = Refl.callByName(ss, "getNrState");
            Object ca = Refl.callByName(ss, "getNrCaState");
            state.flymeCa = ca instanceof Boolean b ? b : null;
            boolean wasConnected = Boolean.TRUE.equals(state.connected);
            state.connected = null;
            if (ss == null || ss.getState() == ServiceState.STATE_POWER_OFF
                    || Boolean.FALSE.equals(registered)) {
                state.connected = false;
            } else if (Boolean.TRUE.equals(registered) && tech instanceof Integer t && nr instanceof Integer n) {
                state.connected = NrDecision.ready(true, t, n);
            } else if (ps == null && Refl.method(ServiceState.class, "getNetworkRegistrationInfo",
                    int.class, int.class) != null) {
                state.connected = false;
            }
            if (Boolean.FALSE.equals(state.connected)) {
                state.icon = NrDecision.UNKNOWN;
                state.displayAdvanced = false;
            } else if (!wasConnected && state.icon == NrDecision.UNKNOWN && Boolean.TRUE.equals(state.connected)) {
                request();
            }
            publish();
        }

        void publish() {
            if (this != current) return;
            if (!state.accepts(state.subId, dataSub())) {
                subscribe();
                return;
            }
            boolean enabled = true;
            try {
                enabled = Settings.Global.getInt(app.getContentResolver(), "mz_nr_ca_enable", 1) != 0;
            } catch (Throwable ignored) {}
            setAdvanced(enabled && state.advanced());
        }
    }
}
