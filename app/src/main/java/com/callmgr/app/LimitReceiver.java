package com.callmgr.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Срабатывает по AlarmManager как страховка, если основной таймер задержался. */
public class LimitReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        CallMonitor m = CallMonitor.current;
        if (m != null) m.onAlarm();
    }
}
