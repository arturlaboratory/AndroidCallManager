package com.callmgr.app;

import android.Manifest;
import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class CallLogReader {

    public static JSONArray read(Context c, Store store, int limit, int offset) throws Exception {
        JSONArray out = new JSONArray();
        if (c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
            return out;

        Bundle q = new Bundle();
        q.putInt(ContentResolver.QUERY_ARG_LIMIT, limit);
        q.putInt(ContentResolver.QUERY_ARG_OFFSET, offset);
        q.putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, new String[]{CallLog.Calls.DATE});
        q.putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);

        String[] cols = {CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE,
                CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME, CallLog.Calls.GEOCODED_LOCATION,
                CallLog.Calls.PHONE_ACCOUNT_ID};

        List<SimHelper.Sim> sims = SimHelper.list(c);

        JSONArray events = store.getEvents();
        int evN = events.length();
        long[] evT = new long[evN];
        long[] evCs = new long[evN];
        String[] evNum = new String[evN];
        String[] evAct = new String[evN];
        boolean[] used = new boolean[evN];
        for (int i = 0; i < evN; i++) {
            JSONObject e = events.getJSONObject(i);
            evT[i] = e.optLong("t");
            evCs[i] = e.optLong("cs");
            evNum[i] = e.optString("number");
            evAct[i] = e.optString("action");
        }

        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, q, null)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                String number = cur.getString(1);
                long date = cur.getLong(3);
                int dur = cur.getInt(4);
                JSONObject o = new JSONObject();
                o.put("id", cur.getLong(0));
                o.put("number", number == null ? "" : number);
                o.put("type", cur.getInt(2));
                o.put("date", date);
                o.put("duration", dur);
                o.put("name", cur.getString(5) == null ? "" : cur.getString(5));
                o.put("geo", cur.getString(6) == null ? "" : cur.getString(6));

                String accId = cur.getString(7);
                SimHelper.Sim sim = SimHelper.byAccount(sims, accId);
                o.put("simSlot", sim == null ? 0 : sim.slot);
                o.put("sim", sim != null ? sim.label() : (accId == null || accId.isEmpty() ? "" : "SIM (не определена)"));

                // Привязка действий сервиса к конкретному звонку по времени начала звонка
                StringBuilder act = new StringBuilder();
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < evN; i++) {
                    if (used[i]) continue;
                    boolean numOk = Store.same(evNum[i], number)
                            || (Store.digits(number).isEmpty() && Store.digits(evNum[i]).isEmpty());
                    if (!numOk) continue;
                    boolean m;
                    if (evCs[i] > 0) m = Math.abs(evCs[i] - date) <= 20000;
                    else m = evT[i] >= date - 10000 && evT[i] <= date + 15000;
                    if (m) {
                        used[i] = true;
                        if (seen.add(evAct[i])) {
                            if (act.length() > 0) act.append("; ");
                            act.append(evAct[i]);
                        }
                    }
                }
                o.put("action", act.toString());
                out.put(o);
            }
        }
        return out;
    }

    /** Контакты, сгруппированные: [{id, name, numbers:[...]}]. */
    public static JSONArray contacts(Context c) throws Exception {
        JSONArray out = new JSONArray();
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return out;
        Uri uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
        String[] cols = {ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER};
        Map<Long, JSONObject> map = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(uri, cols, null, null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC")) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                long id = cur.getLong(0);
                String num = cur.getString(2) == null ? "" : cur.getString(2);
                JSONObject o = map.get(id);
                if (o == null) {
                    o = new JSONObject();
                    o.put("id", id);
                    o.put("name", cur.getString(1) == null ? "" : cur.getString(1));
                    o.put("numbers", new JSONArray());
                    map.put(id, o);
                }
                JSONArray ns = o.getJSONArray("numbers");
                boolean dup = false;
                for (int i = 0; i < ns.length(); i++) if (Store.same(ns.getString(i), num)) dup = true;
                if (!dup && !num.isEmpty()) ns.put(num);
            }
        }
        for (JSONObject o : map.values()) out.put(o);
        return out;
    }

    public static void addContact(Context c, String name, String number) throws Exception {
        if (c.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            throw new IllegalArgumentException("Нет разрешения на изменение контактов (выдайте в приложении)");
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Укажите имя");
        if (Store.digits(number).length() < 3) throw new IllegalArgumentException("Некорректный номер");
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null).build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name.trim()).build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number.trim())
                .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE).build());
        c.getContentResolver().applyBatch(ContactsContract.AUTHORITY, ops);
    }

    public static void deleteContact(Context c, long id) {
        if (c.checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            throw new IllegalArgumentException("Нет разрешения на изменение контактов (выдайте в приложении)");
        c.getContentResolver().delete(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), null, null);
    }
}
