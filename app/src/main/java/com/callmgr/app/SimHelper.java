package com.callmgr.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Информация об активных SIM-картах. */
public class SimHelper {

    public static class Sim {
        public int slot, subId;
        public String name = "", number = "", accountId;

        public String label() {
            StringBuilder b = new StringBuilder("SIM ").append(slot);
            if (!name.isEmpty()) b.append(" · ").append(name);
            if (!number.isEmpty()) b.append(" (").append(number).append(")");
            return b.toString();
        }
    }

    @SuppressWarnings("deprecation")
    public static List<Sim> list(Context c) {
        List<Sim> out = new ArrayList<>();
        try {
            if (c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
                return out;
            SubscriptionManager sm = (SubscriptionManager) c.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            List<SubscriptionInfo> l = sm.getActiveSubscriptionInfoList();
            if (l == null) return out;
            Map<Integer, String> acc = new HashMap<>();
            try {
                TelephonyManager tm = (TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
                TelecomManager tc = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
                if (Build.VERSION.SDK_INT >= 30) {
                    for (PhoneAccountHandle h : tc.getCallCapablePhoneAccounts()) {
                        acc.put(tm.getSubscriptionId(h), h.getId());
                    }
                }
            } catch (Throwable ignored) {
            }
            for (SubscriptionInfo si : l) {
                Sim s = new Sim();
                s.slot = si.getSimSlotIndex() + 1;
                s.subId = si.getSubscriptionId();
                CharSequence dn = si.getDisplayName();
                CharSequence cn = si.getCarrierName();
                s.name = dn != null && dn.length() > 0 ? dn.toString() : (cn != null ? cn.toString() : "");
                try {
                    String n = si.getNumber();
                    s.number = n == null ? "" : n;
                } catch (Throwable ignored) {
                }
                s.accountId = acc.get(s.subId);
                out.add(s);
            }
            Collections.sort(out, (a, b) -> Integer.compare(a.slot, b.slot));
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static Sim byAccount(List<Sim> sims, String accId) {
        if (accId == null || accId.isEmpty()) return null;
        for (Sim s : sims) {
            if (accId.equals(s.accountId) || accId.equals(String.valueOf(s.subId))) return s;
        }
        return null;
    }

    public static Sim bySub(List<Sim> sims, int subId) {
        for (Sim s : sims) if (s.subId == subId) return s;
        return null;
    }

    public static JSONArray toJson(List<Sim> sims) throws Exception {
        JSONArray a = new JSONArray();
        for (Sim s : sims) {
            JSONObject o = new JSONObject();
            o.put("slot", s.slot);
            o.put("subId", s.subId);
            o.put("name", s.name);
            o.put("number", s.number);
            o.put("label", s.label());
            a.put(o);
        }
        return a;
    }
}
