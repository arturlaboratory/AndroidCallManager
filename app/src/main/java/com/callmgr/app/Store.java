package com.callmgr.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.telephony.PhoneNumberUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.UUID;

/** Настройки, правила и журнал действий сервиса. */
public class Store {

    public static class Decision {
        public boolean block;
        public int limit; // секунд, 0 = без лимита (с учётом поправки на дозвон)
        public int comp;  // поправка на дозвон для исходящих, сек
        public String reason = "";
    }

    private static Store inst;

    public static synchronized Store get(Context c) {
        if (inst == null) inst = new Store(c.getApplicationContext());
        return inst;
    }

    private final SharedPreferences sp;
    private final File evFile;
    private JSONObject cfg;
    private JSONArray events = new JSONArray();
    private final File smsFile;
    private JSONArray smsOut = new JSONArray();
    private String pendingOut;
    private long pendingOutAt;

    private Store(Context c) {
        sp = c.getSharedPreferences("callmgr", Context.MODE_PRIVATE);
        evFile = new File(c.getFilesDir(), "events.json");
        smsFile = new File(c.getFilesDir(), "sms_out.json");
        loadCfg();
        loadEvents();
        loadSmsOut();
    }

    // ---------- утилиты ----------

    public static String digits(String n) {
        if (n == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.length(); i++) {
            char ch = n.charAt(i);
            if (ch >= '0' && ch <= '9') b.append(ch);
        }
        return b.toString();
    }

    /** Сравнение номеров по последним (до 10) цифрам, минимум 7. */
    public static boolean same(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.isEmpty() || y.isEmpty()) return false;
        int k = Math.min(Math.min(x.length(), y.length()), 10);
        if (k < 7) return x.equals(y);
        return x.substring(x.length() - k).equals(y.substring(y.length() - k));
    }

    public static String fmtDur(int sec) {
        int h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return h + "ч " + m + "м " + s + "с";
        if (m > 0) return m + "м " + s + "с";
        return s + "с";
    }

    @SuppressWarnings("deprecation")
    private static boolean isEmergency(String number) {
        if (number == null || number.isEmpty()) return false;
        try {
            return PhoneNumberUtils.isEmergencyNumber(number);
        } catch (Throwable t) {
            return false;
        }
    }

    private static String randomPassword() {
        String alphabet = "abcdefghjkmnpqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 8; i++) b.append(alphabet.charAt(r.nextInt(alphabet.length())));
        return b.toString();
    }

    // ---------- конфиг ----------

    private void loadCfg() {
        try {
            cfg = new JSONObject(sp.getString("cfg", "{}"));
        } catch (Exception e) {
            cfg = new JSONObject();
        }
        try {
            if (!cfg.has("global")) cfg.put("global", new JSONObject());
            JSONObject g = cfg.getJSONObject("global");
            if (!g.has("inBlock")) g.put("inBlock", false);
            if (!g.has("outBlock")) g.put("outBlock", false);
            if (!g.has("inLimit")) g.put("inLimit", 0);
            if (!g.has("outLimit")) g.put("outLimit", 0);
            if (!g.has("outDialComp")) g.put("outDialComp", 0);
            if (!cfg.has("rules")) cfg.put("rules", new JSONArray());
            if (!cfg.has("password")) cfg.put("password", randomPassword());
        } catch (Exception ignored) {
        }
        saveCfg();
    }

    private void saveCfg() {
        sp.edit().putString("cfg", cfg.toString()).apply();
    }

    public synchronized boolean isEnabled() {
        return sp.getBoolean("enabled", true);
    }

    public synchronized void setEnabled(boolean v) {
        sp.edit().putBoolean("enabled", v).apply();
    }

    public synchronized String getPassword() {
        return cfg.optString("password", "");
    }

    public synchronized JSONObject publicConfig() {
        try {
            JSONObject o = new JSONObject(cfg.toString());
            o.remove("password");
            o.put("hasPassword", !cfg.optString("password", "").isEmpty());
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public synchronized void setGlobal(JSONObject in) throws Exception {
        JSONObject g = cfg.getJSONObject("global");
        if (in.has("inBlock")) g.put("inBlock", in.optBoolean("inBlock"));
        if (in.has("outBlock")) g.put("outBlock", in.optBoolean("outBlock"));
        if (in.has("inLimit")) g.put("inLimit", Math.max(0, in.optInt("inLimit", 0)));
        if (in.has("outLimit")) g.put("outLimit", Math.max(0, in.optInt("outLimit", 0)));
        if (in.has("outDialComp")) g.put("outDialComp", Math.max(0, Math.min(600, in.optInt("outDialComp", 0))));
        if (in.has("password")) cfg.put("password", in.optString("password", ""));
        saveCfg();
    }

    private static String mode(String m) {
        if ("allow".equals(m) || "block".equals(m)) return m;
        return "inherit";
    }

    private static Object lim(JSONObject in, String key) {
        Object v = in.opt(key);
        if (v == null || v == JSONObject.NULL || "".equals(v)) return JSONObject.NULL;
        int n = in.optInt(key, -1);
        if (n < 0) return JSONObject.NULL;
        return n;
    }

    public synchronized JSONObject upsertRule(JSONObject in) throws Exception {
        String number = in.optString("number", "").trim();
        if (digits(number).length() < 3) throw new IllegalArgumentException("Некорректный номер");
        JSONObject r = new JSONObject();
        String id = in.optString("id", "");
        r.put("number", number);
        r.put("name", in.optString("name", "").trim());
        r.put("inMode", mode(in.optString("inMode", "inherit")));
        r.put("outMode", mode(in.optString("outMode", "inherit")));
        r.put("inLimit", lim(in, "inLimit"));
        r.put("outLimit", lim(in, "outLimit"));

        JSONArray rules = cfg.getJSONArray("rules");
        int idx = -1;
        for (int i = 0; i < rules.length(); i++) {
            JSONObject x = rules.getJSONObject(i);
            if ((!id.isEmpty() && x.optString("id").equals(id)) || same(x.optString("number"), number)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            r.put("id", rules.getJSONObject(idx).getString("id"));
            rules.put(idx, r);
        } else {
            r.put("id", UUID.randomUUID().toString());
            rules.put(r);
        }
        saveCfg();
        return r;
    }

    public synchronized void deleteRule(String id) throws Exception {
        JSONArray rules = cfg.getJSONArray("rules");
        JSONArray n = new JSONArray();
        for (int i = 0; i < rules.length(); i++) {
            JSONObject x = rules.getJSONObject(i);
            if (!x.optString("id").equals(id)) n.put(x);
        }
        cfg.put("rules", n);
        saveCfg();
    }

    private synchronized JSONObject findRule(String number) {
        try {
            JSONArray rules = cfg.getJSONArray("rules");
            for (int i = 0; i < rules.length(); i++) {
                JSONObject x = rules.getJSONObject(i);
                if (same(x.optString("number"), number)) return x;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Решение для звонка: сбросить ли и какой лимит длительности. */
    public synchronized Decision decide(String number, boolean incoming) {
        Decision d = new Decision();
        if (isEmergency(number)) {
            d.reason = "экстренный номер";
            return d;
        }
        try {
            JSONObject g = cfg.getJSONObject("global");
            String p = incoming ? "in" : "out";
            d.block = g.optBoolean(p + "Block", false);
            d.limit = g.optInt(p + "Limit", 0);
            d.reason = "общие настройки";
            JSONObject r = (number == null || number.isEmpty()) ? null : findRule(number);
            if (r != null) {
                String nm = r.optString("name", "");
                d.reason = "правило: " + (nm.isEmpty() ? r.optString("number") : nm);
                String m = r.optString(p + "Mode", "inherit");
                if ("block".equals(m)) d.block = true;
                else if ("allow".equals(m)) d.block = false;
                if (!r.isNull(p + "Limit")) d.limit = r.optInt(p + "Limit", 0);
            }
            if (!incoming && d.limit > 0) {
                d.comp = g.optInt("outDialComp", 0);
                d.limit += d.comp;
            }
        } catch (Exception ignored) {
        }
        return d;
    }

    // ---------- исходящий номер ----------

    public synchronized void setPendingOut(String n) {
        if (n == null || n.isEmpty()) return;
        pendingOut = n;
        pendingOutAt = System.currentTimeMillis();
    }

    public synchronized String takePendingOut() {
        String n = pendingOut;
        boolean fresh = System.currentTimeMillis() - pendingOutAt < 60000;
        pendingOut = null;
        return fresh ? n : null;
    }

    // ---------- события сервиса ----------

    private void loadEvents() {
        try {
            if (evFile.exists()) {
                FileInputStream in = new FileInputStream(evFile);
                byte[] b = new byte[(int) evFile.length()];
                int off = 0;
                while (off < b.length) {
                    int r = in.read(b, off, b.length - off);
                    if (r < 0) break;
                    off += r;
                }
                in.close();
                events = new JSONArray(new String(b, StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            events = new JSONArray();
        }
    }

    private void saveEvents() {
        try {
            FileOutputStream o = new FileOutputStream(evFile);
            o.write(events.toString().getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Exception ignored) {
        }
    }

    public void addEvent(String number, boolean incoming, String action) {
        addEvent(number, incoming, action, 0);
    }

    /** cs — время начала звонка (мс), по нему событие привязывается к строке журнала. */
    public synchronized void addEvent(String number, boolean incoming, String action, long cs) {
        try {
            long now = System.currentTimeMillis();
            for (int i = events.length() - 1; i >= 0 && i >= events.length() - 5; i--) {
                JSONObject e = events.getJSONObject(i);
                if (now - e.optLong("t") < 5000 && e.optString("action").equals(action)
                        && (same(e.optString("number"), number) || (digits(number).isEmpty() && e.optString("number").isEmpty())))
                    return;
            }
            JSONObject e = new JSONObject();
            e.put("t", now);
            e.put("number", number == null ? "" : number);
            e.put("dir", incoming ? "in" : "out");
            e.put("action", action);
            e.put("cs", cs);
            events.put(e);
            while (events.length() > 1000) events.remove(0);
            saveEvents();
        } catch (Exception ignored) {
        }
    }

    /** Новые первыми. */
    public synchronized JSONArray getEvents() {
        JSONArray r = new JSONArray();
        try {
            for (int i = events.length() - 1; i >= 0; i--) r.put(events.get(i));
        } catch (Exception ignored) {
        }
        return r;
    }

    public synchronized void clearEvents() {
        events = new JSONArray();
        saveEvents();
    }

    // ---------- SMS, отправленные из менеджера ----------

    private void loadSmsOut() {
        try {
            if (smsFile.exists()) {
                FileInputStream in = new FileInputStream(smsFile);
                byte[] b = new byte[(int) smsFile.length()];
                int off = 0;
                while (off < b.length) {
                    int r = in.read(b, off, b.length - off);
                    if (r < 0) break;
                    off += r;
                }
                in.close();
                smsOut = new JSONArray(new String(b, StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            smsOut = new JSONArray();
        }
    }

    public synchronized void addSmsOut(String number, String body, int subId) {
        try {
            JSONObject e = new JSONObject();
            e.put("t", System.currentTimeMillis());
            e.put("number", number);
            e.put("body", body);
            e.put("sub", subId);
            smsOut.put(e);
            while (smsOut.length() > 2000) smsOut.remove(0);
            FileOutputStream o = new FileOutputStream(smsFile);
            o.write(smsOut.toString().getBytes(StandardCharsets.UTF_8));
            o.close();
        } catch (Exception ignored) {
        }
    }

    public synchronized JSONArray getSmsOut() {
        try {
            return new JSONArray(smsOut.toString());
        } catch (Exception e) {
            return new JSONArray();
        }
    }
}
