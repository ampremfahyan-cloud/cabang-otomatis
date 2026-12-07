package com.cabangotomatis;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    public static final String PREFS = "cabang_prefs";
    public static final String KEY_PACKAGES = "packages";
    public static final String KEY_PACKAGES2 = "packages2";
    public static final String KEY_DELAY1 = "delay1";
    public static final String KEY_DELAY2 = "delay2";
    public static final String KEY_HOME1 = "home1";
    public static final String KEY_HOME2 = "home2";

    private EditText etPackages, etPackages2, etDelay1, etDelay2, etHome1, etHome2;
    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        etPackages = findViewById(R.id.etPackages);
        etPackages2 = findViewById(R.id.etPackages2);
        etDelay1 = findViewById(R.id.etDelay1);
        etDelay2 = findViewById(R.id.etDelay2);
        etHome1 = findViewById(R.id.etHome1);
        etHome2 = findViewById(R.id.etHome2);
        Button btnAccess = findViewById(R.id.btnAccess);
        Button btnStart = findViewById(R.id.btnStart);

        SharedPreferences sp = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        etPackages.setText(sp.getString(KEY_PACKAGES, "com.adv1\ncom.adv2"));
        etPackages2.setText(sp.getString(KEY_PACKAGES2, ""));
        etDelay1.setText(String.valueOf(sp.getInt(KEY_DELAY1, 8)));
        etDelay2.setText(String.valueOf(sp.getInt(KEY_DELAY2, 11)));
        etHome1.setText(String.valueOf(sp.getInt(KEY_HOME1, 3)));
        etHome2.setText(String.valueOf(sp.getInt(KEY_HOME2, 1)));

        btnAccess.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });

        btnStart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveConfig();
                if (AutoService.instance == null) {
                    Toast.makeText(MainActivity.this,
                            "Aktifkan dulu izin Aksesibilitas untuk Cabang Otomatis",
                            Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    return;
                }
                AutoService.instance.startRun();
                moveTaskToBack(true); // panel melayang tetap tampil di layar
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
    }

    private void saveConfig() {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_PACKAGES, etPackages.getText().toString())
                .putString(KEY_PACKAGES2, etPackages2.getText().toString())
                .putInt(KEY_DELAY1, parse(etDelay1, 8, 1))
                .putInt(KEY_DELAY2, parse(etDelay2, 11, 1))
                .putInt(KEY_HOME1, parse(etHome1, 3, 0))
                .putInt(KEY_HOME2, parse(etHome2, 1, 0))
                .apply();
    }

    private int parse(EditText et, int def, int min) {
        try {
            int v = Integer.parseInt(et.getText().toString().trim());
            return v >= min ? v : def;
        } catch (Exception e) {
            return def;
        }
    }

    private void updateStatus() {
        boolean on = isServiceEnabled();
        tvStatus.setText(on
                ? "Aksesibilitas: AKTIF. Panel melayang sudah tampil di layar."
                : "Aksesibilitas: BELUM aktif. Tekan tombol di bawah, pilih \"Cabang Otomatis\", lalu aktifkan.");
    }

    private boolean isServiceEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        String target = getPackageName() + "/" + AutoService.class.getName();
        for (String s : enabled.split(":")) {
            if (s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }
}
