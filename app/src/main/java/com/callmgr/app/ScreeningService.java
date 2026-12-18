package com.callmgr.app;

import android.telecom.Call;
import android.telecom.CallScreeningService;

/** Блокировка звонков ещё до начала (работает, если приложению назначена роль фильтра звонков). */
public class ScreeningService extends CallScreeningService {

    @Override
    public void onScreenCall(Call.Details details) {
        Store s = Store.get(this);
        String num = details.getHandle() != null ? details.getHandle().getSchemeSpecificPart() : null;
        boolean incoming = details.getCallDirection() == Call.Details.DIRECTION_INCOMING;
        if (!incoming) s.setPendingOut(num);

        Store.Decision d = s.decide(num, incoming);
        CallResponse.Builder b = new CallResponse.Builder();
        if (d.block) {
            b.setDisallowCall(true);
            if (incoming) {
                b.setRejectCall(true);
                b.setSkipNotification(true);
            }
            s.addEvent(num, incoming, "Заблокирован " + (incoming ? "входящий" : "исходящий") + " (" + d.reason + ")", System.currentTimeMillis());
        }
        respondToCall(details, b.build());
    }
}
