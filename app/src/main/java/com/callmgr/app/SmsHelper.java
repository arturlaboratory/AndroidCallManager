package com.callmgr.app;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SmsHelper {

    static String key(String n) {
        String d = Store.digits(n);
        if (d.length() >= 7) return d.substring(Math.max(0, d.length() - 10));
        return n == null ? "" : n.trim().toLowerCase(Locale.ROOT);
    }

    private static void putSim(JSONObject o, List<SimHelper.Sim> sims, int subId) throws Exception {
        SimHelper.Sim s = SimHelper.bySub(sims, subId);
        o.put("simSlot", s == null ? 0 : s.slot);
        o.put("sim", s != null ? s.label() : (subId > 0 ? "SIM (не определена)" : ""));
    }

    /** Все SMS системы + отправленные из менеджера, новые первыми. */
    public static List<JSONObject> readAll(Context c, Store store) throws Exception {
        List<JSONObject> list = new ArrayList<>();
        List<SimHelper.Sim> sims = SimHelper.list(c);
        if (c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
            Bundle q = new Bundle();
            q.putInt(ContentResolver.QUERY_ARG_LIMIT, 20000);
            q.putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, new String[]{Telephony.Sms.DATE});
            q.putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
            String[] cols = {Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE,
                    Telephony.Sms.TYPE, Telephony.Sms.READ, Telephony.Sms.SUBSCRIPTION_ID};
            try (Cursor cur = c.getContentResolver().query(Telephony.Sms.CONTENT_URI, cols, q, null)) {
                if (cur != null) {
                    while (cur.moveToNext()) {
                        JSONObject o = new JSONObject();
                        String a = cur.getString(1) == null ? "" : cur.getString(1);
                        o.put("id", cur.getLong(0));
                        o.put("number", a);
                        o.put("key", key(a));
                        o.put("body", cur.getString(2) == null ? "" : cur.getString(2));
                        o.put("date", cur.getLong(3));
                        o.put("type", cur.getInt(4));
                        o.put("read", cur.getInt(5));
                        putSim(o, sims, cur.getInt(6));
                        list.add(o);
                    }
                }
            }
        }
        JSONArray own = store.getSmsOut();
        List<JSONObject> extra = new ArrayList<>();
        for (int i = 0; i < own.length(); i++) {
            JSONObject e = own.getJSONObject(i);
            long t = e.optLong("t");
            String k = key(e.optString("number"));
            String body = e.optString("body");
            boolean dup = false;
            for (JSONObject s : list) {
                long d = s.optLong("date");
                if (d < t - 120000) break;
                if (d > t + 120000) continue;
                if (s.optInt("type") == 2 && s.optString("key").equals(k) && s.optString("body").equals(body)) {
                    dup = true;
                    break;
                }
            }
            if (dup) continue;
            JSONObject o = new JSONObject();
            o.put("id", -1 - i);
            o.put("number", e.optString("number"));
            o.put("key", k);
            o.put("body", body);
            o.put("date", t);
            o.put("type", 2);
            o.put("read", 1);
            o.put("app", true);
            putSim(o, sims, e.optInt("sub", -1));
            extra.add(o);
        }
        if (!extra.isEmpty()) {
            list.addAll(extra);
            Collections.sort(list, (a, b) -> Long.compare(b.optLong("date"), a.optLong("date")));
        }
        return list;
    }

    public static JSONArray threads(List<JSONObject> all) throws Exception {
        Map<String, JSONObject> m = new LinkedHashMap<>();
        for (JSONObject s : all) {
            String k = s.optString("key");
            JSONObject t = m.get(k);
            if (t == null) {
                t = new JSONObject();
                t.put("number", s.optString("number"));
                t.put("last", s.optString("body"));
                t.put("date", s.optLong("date"));
                t.put("type", s.optInt("type"));
                t.put("count", 0);
                t.put("unread", 0);
                m.put(k, t);
            }
            t.put("count", t.optInt("count") + 1);
            if (s.optInt("type") == 1 && s.optInt("read") == 0) t.put("unread", t.optInt("unread") + 1);
        }
        return new JSONArray(new ArrayList<>(m.values()));
    }

    public static JSONArray messages(List<JSONObject> all, String number, String q, int limit) {
        JSONArray out = new JSONArray();
        String k = number == null || number.isEmpty() ? null : key(number);
        String ql = q == null ? "" : q.toLowerCase(Locale.ROOT);
        for (JSONObject s : all) {
            if (k != null && !s.optString("key").equals(k)) continue;
            if (!ql.isEmpty() && !s.optString("body").toLowerCase(Locale.ROOT).contains(ql)
                    && !s.optString("number").toLowerCase(Locale.ROOT).contains(ql)) continue;
            out.put(s);
            if (out.length() >= limit) break;
        }
        return out;
    }

    /** subId <= 0 — SIM по умолчанию для SMS. */
    public static void send(Context c, Store store, String number, String body, int subId) throws Exception {
        if (c.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED)
            throw new IllegalArgumentException("Нет разрешения на отправку SMS (выдайте в приложении)");
        number = number == null ? "" : number.trim();
        if (Store.digits(number).length() < 3) throw new IllegalArgumentException("Некорректный номер");
        if (body == null || body.trim().isEmpty()) throw new IllegalArgumentException("Пустое сообщение");
        if (body.length() > 1600) throw new IllegalArgumentException("Слишком длинное сообщение");

        int sub = subId > 0 ? subId : SubscriptionManager.getDefaultSmsSubscriptionId();
        if (subId > 0 && SimHelper.bySub(SimHelper.list(c), subId) == null)
            throw new IllegalArgumentException("Выбранная SIM-карта недоступна");
        SmsManager sm;
        if (sub > 0) {
            sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(SmsManager.class).createForSubscriptionId(sub)
                    : SmsManager.getSmsManagerForSubscriptionId(sub);
        } else {
            sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
        }
        ArrayList<String> parts = sm.divideMessage(body);
        if (parts.size() > 1) sm.sendMultipartTextMessage(number, null, parts, null, null);
        else sm.sendTextMessage(number, null, body, null, null);
        store.addSmsOut(number, body, sub);
    }
}
