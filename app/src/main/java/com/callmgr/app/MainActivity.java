package com.callmgr.app;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private TextView info;
    private Button toggle;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private Button addBtn(LinearLayout ll, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        ll.addView(b);
        return b;
    }

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        ScrollView sv = new ScrollView(this);
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(16), dp(16), dp(16), dp(16));
        sv.addView(ll);
        setContentView(sv);

        TextView title = new TextView(this);
        title.setText("Менеджер звонков");
        title.setTextSize(22);
        ll.addView(title);

        info = new TextView(this);
        info.setTextSize(15);
        info.setPadding(0, dp(10), 0, dp(10));
        ll.addView(info);

        addBtn(ll, "1. Выдать разрешения", v -> requestPerms());
        addBtn(ll, "2. Назначить фильтр звонков (рекомендуется)", v -> requestRole());
        addBtn(ll, "3. Отключить оптимизацию батареи", v -> requestBattery());
        toggle = addBtn(ll, "Остановить сервис", v -> {
            Store st = Store.get(this);
            if (CallService.running) {
                st.setEnabled(false);
                stopService(new Intent(this, CallService.class));
            } else {
                st.setEnabled(true);
                CallService.start(this);
            }
            v.postDelayed(this::refresh, 600);
        });
        addBtn(ll, "Открыть веб-интерфейс", v -> startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("http://127.0.0.1:" + WebServer.PORT))));
        requestPerms();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Store.get(this).isEnabled() && !CallService.running) {
            try {
                CallService.start(this);
            } catch (Exception ignored) {
            }
        }
        info.postDelayed(this::refresh, 500);
        refresh();
    }

    private boolean has(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private String mark(boolean ok) {
        return ok ? "✔ " : "✘ ";
    }

    private void refresh() {
        Store st = Store.get(this);
        RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
        boolean role = rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        String pass = st.getPassword();
        StringBuilder b = new StringBuilder();
        b.append(mark(CallService.running)).append("Сервис: ").append(CallService.running ? "запущен" : "остановлен").append("\n");
        b.append("Адрес: http://").append(CallService.localIp()).append(":").append(WebServer.PORT).append("\n");
        b.append("Логин: любой, пароль: ").append(pass.isEmpty() ? "(отключён)" : pass).append("\n\n");
        b.append(mark(has(Manifest.permission.READ_PHONE_STATE))).append("Состояние телефона\n");
        b.append(mark(has(Manifest.permission.READ_CALL_LOG))).append("Журнал звонков\n");
        b.append(mark(has(Manifest.permission.READ_CONTACTS))).append("Контакты\n");
        b.append(mark(has(Manifest.permission.ANSWER_PHONE_CALLS))).append("Сброс звонков\n");
        b.append(mark(has(Manifest.permission.PROCESS_OUTGOING_CALLS))).append("Перехват исходящих\n");
        b.append(mark(has(Manifest.permission.READ_PHONE_NUMBERS))).append("Номера SIM-карт\n");
        b.append(mark(has(Manifest.permission.READ_SMS))).append("Чтение SMS\n");
        b.append(mark(has(Manifest.permission.SEND_SMS))).append("Отправка SMS\n");
        b.append(mark(has(Manifest.permission.WRITE_CONTACTS))).append("Изменение контактов\n");
        b.append(mark(role)).append("Фильтр звонков (блокировка до начала звонка)\n");
        info.setText(b.toString());
        toggle.setText(CallService.running ? "Остановить сервис" : "Запустить сервис");
    }

    private void requestPerms() {
        List<String> need = new ArrayList<>();
        String[] all = {Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS, Manifest.permission.ANSWER_PHONE_CALLS,
                Manifest.permission.PROCESS_OUTGOING_CALLS,
                Manifest.permission.READ_PHONE_NUMBERS, Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS, Manifest.permission.WRITE_CONTACTS};
        for (String p : all) if (!has(p)) need.add(p);
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS))
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 100);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        refresh();
    }

    private void requestRole() {
        RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 1);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        refresh();
    }

    private void requestBattery() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (!pm.isIgnoringBatteryOptimizations(getPackageName())) {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
            }
        } catch (Exception ignored) {
        }
    }
}
