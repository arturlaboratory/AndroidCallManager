package com.callmgr.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && Store.get(c).isEnabled()) {
            try {
                CallService.start(c);
            } catch (Exception ignored) {
            }
        }
    }
}
