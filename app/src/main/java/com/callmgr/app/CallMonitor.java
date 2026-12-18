package com.callmgr.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;

/** Следит за состоянием звонка, применяет запреты и лимиты длительности. */
public class CallMonitor {

    static volatile CallMonitor current;

    private final Context ctx;
    private final Store store;
    private final Handler h = new Handler(Looper.getMainLooper());

    private boolean incoming, active, ringing, ringHandled, registered;
    private boolean fired, loggedOk, loggedFail;
    private int retries;
    private String number;
    private long callStartWall;   // время начала звонка (для сопоставления с журналом)
    private long deadline;        // elapsedRealtime, когда нужно сбросить
    private Store.Decision curDec;
    private Runnable ringTask;
    private PowerManager.WakeLock wl;

    /** Проверка раз в секунду по elapsedRealtime (не зависит от «сна» процессора). */
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!active || deadline == 0) return;
            long left = deadline - SystemClock.elapsedRealtime();
            if (left <= 0) fire();
            else h.postDelayed(this, Math.min(left, 1000));
        }
    };
    private final Runnable retry = new Runnable() {
        @Override
        public void run() {
            if (active) doEnd();
        }
    };

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(a)) {
                onState(i.getStringExtra(TelephonyManager.EXTRA_STATE),
                        i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER));
            } else if (Intent.ACTION_NEW_OUTGOING_CALL.equals(a)) {
                String n = i.getStringExtra(Intent.EXTRA_PHONE_NUMBER);
                store.setPendingOut(n);
                Store.Decision d = store.decide(n, false);
                if (d.block && isOrderedBroadcast()) {
                    setResultData(null); // отменяем исходящий вызов до его начала
                    store.addEvent(n, false, "Заблокирован исходящий (" + d.reason + ")", System.currentTimeMillis());
                }
            }
        }
    };

    public CallMonitor(Context c) {
        ctx = c.getApplicationContext();
        store = Store.get(ctx);
    }

    public void start() {
        if (registered) return;
        IntentFilter f = new IntentFilter();
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        f.addAction(Intent.ACTION_NEW_OUTGOING_CALL);
        f.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY);
        ctx.registerReceiver(rx, f, Context.RECEIVER_EXPORTED);
        registered = true;
        current = this;
    }

    public void stop() {
        if (registered) {
            try {
                ctx.unregisterReceiver(rx);
            } catch (Exception ignored) {
            }
            registered = false;
        }
        reset();
        if (current == this) current = null;
    }

    @SuppressWarnings("deprecation")
    public static boolean endCall(Context c) {
        try {
            if (c.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED)
                return false;
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            return tm != null && tm.endCall();
        } catch (Throwable t) {
            return false;
        }
    }

    private PendingIntent alarmIntent() {
        return PendingIntent.getBroadcast(ctx, 7, new Intent(ctx, LimitReceiver.class).setAction("com.callmgr.app.LIMIT"),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void reset() {
        h.removeCallbacks(ticker);
        h.removeCallbacks(retry);
        if (ringTask != null) h.removeCallbacks(ringTask);
        ringTask = null;
        try {
            ((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).cancel(alarmIntent());
        } catch (Throwable ignored) {
        }
        try {
            if (wl != null && wl.isHeld()) wl.release();
        } catch (Throwable ignored) {
        }
        wl = null;
        active = false;
        ringing = false;
        ringHandled = false;
        incoming = false;
        fired = false;
        loggedOk = false;
        loggedFail = false;
        retries = 0;
        deadline = 0;
        callStartWall = 0;
        curDec = null;
        number = null;
    }

    private void scheduleLimit(Store.Decision d) {
        curDec = d;
        long ms = d.limit * 1000L;
        deadline = SystemClock.elapsedRealtime() + ms;
        // 1) не даём процессору уснуть на время звонка с лимитом (иначе таймер «замирает»)
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "callmgr:limit");
            wl.setReferenceCounted(false);
            wl.acquire(ms + 120000L);
        } catch (Throwable ignored) {
        }
        // 2) основной таймер
        h.postDelayed(ticker, Math.min(ms, 1000));
        // 3) страховка: будильник, который будит устройство
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, alarmIntent());
            else
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, alarmIntent());
        } catch (Throwable ignored) {
        }
    }

    void onAlarm() {
        if (active && deadline != 0 && SystemClock.elapsedRealtime() >= deadline - 1500) fire();
    }

    private void fire() {
        if (!active || fired) return;
        fired = true;
        doEnd();
    }

    private String limText(Store.Decision d) {
        return Store.fmtDur(d.limit - d.comp) + (d.comp > 0 ? " + " + d.comp + "с на дозвон" : "");
    }

    private void doEnd() {
        boolean ok = endCall(ctx);
        Store.Decision d = curDec;
        if (d != null) {
            if (ok && !loggedOk) {
                loggedOk = true;
                store.addEvent(number, incoming, "Сброшен по лимиту " + limText(d) + " (" + d.reason + ")", callStartWall);
            } else if (!ok && !loggedFail && !loggedOk) {
                loggedFail = true;
                store.addEvent(number, incoming, "Не удалось сбросить по лимиту (нет разрешения?)", callStartWall);
            }
        }
        if (retries++ < 8) h.postDelayed(retry, 2000); // если звонок не завершился — повторяем
    }

    private void checkRing() {
        Store.Decision d = store.decide(number, true);
        if (d.block) {
            boolean ok = endCall(ctx);
            store.addEvent(number, true, ok ? "Сброшен входящий (" + d.reason + ")"
                    : "Не удалось сбросить входящий (нет разрешения?)", callStartWall);
        }
    }

    private void onState(String st, String num) {
        if (st == null) return;
        long now = System.currentTimeMillis();
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(st)) {
            if (active) return; // звонок на второй линии игнорируем, чтобы не сбить состояние текущего
            if (!ringing) {
                ringing = true;
                callStartWall = now;
            }
            incoming = true;
            if (num != null && !num.isEmpty()) number = num;
            if (!ringHandled) {
                if (number != null) {
                    ringHandled = true;
                    checkRing();
                } else if (ringTask == null) {
                    ringTask = () -> {
                        if (!ringHandled) {
                            ringHandled = true;
                            checkRing();
                        }
                    };
                    h.postDelayed(ringTask, 1500);
                }
            }
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(st)) {
            if (!active) {
                active = true;
                if (ringing) {
                    incoming = true;
                } else {
                    incoming = false;
                    number = store.takePendingOut();
                    callStartWall = now;
                }
                ringing = false;
                Store.Decision d = store.decide(number, incoming);
                if (d.block) {
                    boolean ok = endCall(ctx);
                    store.addEvent(number, incoming, ok ? "Сброшен " + (incoming ? "входящий" : "исходящий") + " (" + d.reason + ")"
                            : "Не удалось сбросить звонок (нет разрешения?)", callStartWall);
                } else if (d.limit > 0) {
                    scheduleLimit(d);
                }
            }
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(st)) {
            reset();
        }
    }
}
