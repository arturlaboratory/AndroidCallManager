package com.callmgr.app;

import android.Manifest;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Минимальный HTTP-сервер (порт 8041) с REST API и веб-интерфейсом. */
public class WebServer {

    public static final int PORT = 8041;

    private final Context ctx;
    private final Store store;
    private ServerSocket ss;
    private ExecutorService pool;
    private volatile boolean run;
    private byte[] indexCache;

    public WebServer(Context c) {
        ctx = c.getApplicationContext();
        store = Store.get(ctx);
    }

    public void start() throws IOException {
        ss = new ServerSocket();
        ss.setReuseAddress(true);
        ss.bind(new InetSocketAddress(PORT));
        run = true;
        pool = Executors.newCachedThreadPool();
        Thread t = new Thread(() -> {
            while (run) {
                try {
                    final Socket s = ss.accept();
                    pool.execute(() -> handle(s));
                } catch (Exception e) {
                    if (!run) break;
                }
            }
        }, "web-accept");
        t.setDaemon(true);
        t.start();
    }

    public void stop() {
        run = false;
        try {
            if (ss != null) ss.close();
        } catch (Exception ignored) {
        }
        if (pool != null) pool.shutdownNow();
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 16384) break;
        }
        if (c == -1 && sb.length() == 0) return null;
        return sb.toString();
    }

    private boolean authorized(Map<String, String> h) {
        String pass = store.getPassword();
        if (pass.isEmpty()) return true;
        String a = h.get("authorization");
        if (a == null || !a.startsWith("Basic ")) return false;
        try {
            String dec = new String(Base64.decode(a.substring(6).trim(), Base64.DEFAULT), StandardCharsets.UTF_8);
            int i = dec.indexOf(':');
            String given = i >= 0 ? dec.substring(i + 1) : dec;
            return MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), pass.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    private void handle(Socket s) {
        try {
            s.setSoTimeout(15000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = new BufferedOutputStream(s.getOutputStream());
            String line = readLine(in);
            if (line == null || line.isEmpty()) return;
            String[] p = line.split(" ");
            if (p.length < 2) return;
            String method = p[0].toUpperCase(Locale.ROOT);
            String target = p[1];

            Map<String, String> h = new HashMap<>();
            String l;
            while ((l = readLine(in)) != null && !l.isEmpty()) {
                int i = l.indexOf(':');
                if (i > 0) h.put(l.substring(0, i).trim().toLowerCase(Locale.ROOT), l.substring(i + 1).trim());
            }
            int len = 0;
            try {
                len = Integer.parseInt(h.containsKey("content-length") ? h.get("content-length") : "0");
            } catch (Exception ignored) {
            }
            if (len > 1000000) {
                send(out, 413, "text/plain; charset=utf-8", "Too large".getBytes(), null);
                return;
            }
            byte[] body = new byte[len];
            int off = 0;
            while (off < len) {
                int r = in.read(body, off, len - off);
                if (r < 0) break;
                off += r;
            }

            if (!authorized(h)) {
                send(out, 401, "text/plain; charset=utf-8", "Unauthorized".getBytes(),
                        "WWW-Authenticate: Basic realm=\"Call Manager\"\r\n");
                return;
            }

            String path = target, query = "";
            int q = target.indexOf('?');
            if (q >= 0) {
                path = target.substring(0, q);
                query = target.substring(q + 1);
            }
            try {
                route(out, method, path, parseQuery(query), new String(body, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                json(out, 400, new JSONObject().put("error", String.valueOf(e.getMessage())));
            } catch (Exception e) {
                json(out, 500, new JSONObject().put("error", String.valueOf(e)));
            }
        } catch (Exception ignored) {
        } finally {
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static Map<String, String> parseQuery(String q) {
        Map<String, String> m = new HashMap<>();
        if (q == null || q.isEmpty()) return m;
        for (String kv : q.split("&")) {
            int i = kv.indexOf('=');
            try {
                if (i > 0) m.put(kv.substring(0, i), java.net.URLDecoder.decode(kv.substring(i + 1), "UTF-8"));
            } catch (Exception ignored) {
            }
        }
        return m;
    }

    private static int intParam(Map<String, String> q, String k, int def, int max) {
        try {
            return Math.max(0, Math.min(max, Integer.parseInt(q.get(k))));
        } catch (Exception e) {
            return def;
        }
    }

    private boolean has(String perm) {
        return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void route(OutputStream out, String method, String path, Map<String, String> q, String body) throws Exception {
        if (method.equals("GET") && (path.equals("/") || path.equals("/index.html"))) {
            if (indexCache == null) {
                InputStream in = ctx.getAssets().open("index.html");
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
                indexCache = bo.toByteArray();
            }
            send(out, 200, "text/html; charset=utf-8", indexCache, null);
            return;
        }
        if (method.equals("GET") && path.equals("/api/status")) {
            JSONObject st = new JSONObject();
            st.put("running", true);
            st.put("ip", CallService.localIp());
            st.put("port", PORT);
            JSONObject perms = new JSONObject();
            perms.put("callLog", has(Manifest.permission.READ_CALL_LOG));
            perms.put("contacts", has(Manifest.permission.READ_CONTACTS));
            perms.put("phoneState", has(Manifest.permission.READ_PHONE_STATE));
            perms.put("endCall", has(Manifest.permission.ANSWER_PHONE_CALLS));
            perms.put("sms", has(Manifest.permission.READ_SMS));
            perms.put("sendSms", has(Manifest.permission.SEND_SMS));
            perms.put("writeContacts", has(Manifest.permission.WRITE_CONTACTS));
            st.put("perms", perms);
            RoleManager rm = (RoleManager) ctx.getSystemService(Context.ROLE_SERVICE);
            st.put("screeningRole", rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING));
            json(out, 200, st);
            return;
        }
        if (method.equals("GET") && path.equals("/api/calls")) {
            json(out, 200, CallLogReader.read(ctx, store, intParam(q, "limit", 300, 2000), intParam(q, "offset", 0, 1000000)));
            return;
        }
        if (method.equals("GET") && path.equals("/api/contacts")) {
            json(out, 200, CallLogReader.contacts(ctx));
            return;
        }
        if (method.equals("GET") && path.equals("/api/sims")) {
            json(out, 200, SimHelper.toJson(SimHelper.list(ctx)));
            return;
        }
        if (method.equals("GET") && path.equals("/api/config")) {
            json(out, 200, store.publicConfig());
            return;
        }
        if (method.equals("PUT") && path.equals("/api/global")) {
            store.setGlobal(new JSONObject(body));
            json(out, 200, store.publicConfig());
            return;
        }
        if (method.equals("POST") && path.equals("/api/rules")) {
            json(out, 200, store.upsertRule(new JSONObject(body)));
            return;
        }
        if (method.equals("DELETE") && path.startsWith("/api/rules/")) {
            store.deleteRule(path.substring("/api/rules/".length()));
            json(out, 200, new JSONObject().put("ok", true));
            return;
        }
        if (method.equals("GET") && path.equals("/api/events")) {
            json(out, 200, store.getEvents());
            return;
        }
        if (method.equals("POST") && path.equals("/api/events/clear")) {
            store.clearEvents();
            json(out, 200, new JSONObject().put("ok", true));
            return;
        }
        if (method.equals("POST") && path.equals("/api/contacts")) {
            JSONObject j = new JSONObject(body);
            CallLogReader.addContact(ctx, j.optString("name"), j.optString("number"));
            json(out, 200, new JSONObject().put("ok", true));
            return;
        }
        if (method.equals("DELETE") && path.startsWith("/api/contacts/")) {
            long id;
            try {
                id = Long.parseLong(path.substring("/api/contacts/".length()));
            } catch (Exception e) {
                throw new IllegalArgumentException("bad id");
            }
            CallLogReader.deleteContact(ctx, id);
            json(out, 200, new JSONObject().put("ok", true));
            return;
        }
        if (method.equals("GET") && path.equals("/api/sms/threads")) {
            json(out, 200, SmsHelper.threads(SmsHelper.readAll(ctx, store)));
            return;
        }
        if (method.equals("GET") && path.equals("/api/sms")) {
            String num = q.get("number");
            json(out, 200, SmsHelper.messages(SmsHelper.readAll(ctx, store), num, q.get("q"),
                    intParam(q, "limit", num == null ? 200 : 1000, 5000)));
            return;
        }
        if (method.equals("POST") && path.equals("/api/sms/send")) {
            JSONObject j = new JSONObject(body);
            SmsHelper.send(ctx, store, j.optString("number"), j.optString("body"), j.optInt("subId", 0));
            json(out, 200, new JSONObject().put("ok", true));
            return;
        }
        json(out, 404, new JSONObject().put("error", "not found"));
    }

    private void json(OutputStream out, int code, Object o) throws IOException {
        send(out, code, "application/json; charset=utf-8", o.toString().getBytes(StandardCharsets.UTF_8), null);
    }

    private static String statusText(int c) {
        switch (c) {
            case 200: return "OK";
            case 400: return "Bad Request";
            case 401: return "Unauthorized";
            case 404: return "Not Found";
            case 413: return "Payload Too Large";
            default: return "Error";
        }
    }

    private void send(OutputStream out, int code, String type, byte[] body, String extra) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(code).append(' ').append(statusText(code)).append("\r\n");
        sb.append("Content-Type: ").append(type).append("\r\n");
        sb.append("Content-Length: ").append(body.length).append("\r\n");
        sb.append("Cache-Control: no-store\r\n");
        sb.append("Connection: close\r\n");
        if (extra != null) sb.append(extra);
        sb.append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }
}
