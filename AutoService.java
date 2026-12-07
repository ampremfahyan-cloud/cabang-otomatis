package com.cabangotomatis;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Service aksesibilitas (tanpa root): panel melayang + urutan buka aplikasi.
 *
 * Putaran 1: buka app -> tunggu loading -> tekan Home -> jeda -> app berikutnya ...
 * Putaran 2: sama, dengan jeda putaran 2 dan urutan putaran 2 (kalau diisi).
 *
 * Jeda loading bisa diatur:
 *  - umum per putaran (layar utama)
 *  - khusus per app, tulis "com.adv3=15" di daftar
 *  - langsung saat jalan lewat tombol -1 / +1 / 0 di panel melayang
 */
public class AutoService extends AccessibilityService {

    public static AutoService instance;

    private static final int TOTAL_ROUNDS = 2;

    private static class Entry {
        final String pkg;
        final int sec; // -1 = pakai jeda umum

        Entry(String pkg, int sec) {
            this.pkg = pkg;
            this.sec = sec;
        }
    }

    private static final int PHASE_IDLE = 0;
    private static final int PHASE_LOADING = 1;
    private static final int PHASE_HOME = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private View panel;
    private TextView tvStatus;
    private TextView tvExtra;

    private boolean running = false;
    private int round = 0;
    private int index = 0;
    private int phase = PHASE_IDLE;
    private long homeDueAt = 0;
    private int extra = 0; // tambahan/pengurangan detik dari panel

    private List<Entry> packages1 = new ArrayList<>();
    private List<Entry> packages2 = new ArrayList<>();
    private int load1 = 8, load2 = 11;
    private int home1 = 3, home2 = 1;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        showPanel();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // tidak dipakai
    }

    @Override
    public void onInterrupt() {
        stopRun("Dihentikan sistem");
    }

    @Override
    public void onDestroy() {
        stopRun(null);
        removePanel();
        instance = null;
        super.onDestroy();
    }

    // ---------------------------------------------------------------- logika

    /** Baris "com.adv3" atau "com.adv3=15". */
    private List<Entry> parseList(String raw) {
        List<Entry> out = new ArrayList<>();
        for (String line : raw.split("\\r?\\n")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            String pkg = s;
            int sec = -1;
            int eq = s.indexOf('=');
            if (eq > 0) {
                pkg = s.substring(0, eq).trim();
                try {
                    int v = Integer.parseInt(s.substring(eq + 1).trim());
                    if (v > 0) sec = v;
                } catch (Exception ignored) {
                }
            }
            if (!pkg.isEmpty()) out.add(new Entry(pkg, sec));
        }
        return out;
    }

    public void startRun() {
        if (running) return;

        SharedPreferences sp = getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        packages1 = parseList(sp.getString(MainActivity.KEY_PACKAGES, ""));
        packages2 = parseList(sp.getString(MainActivity.KEY_PACKAGES2, ""));
        load1 = sp.getInt(MainActivity.KEY_DELAY1, 8);
        load2 = sp.getInt(MainActivity.KEY_DELAY2, 11);
        home1 = sp.getInt(MainActivity.KEY_HOME1, 3);
        home2 = sp.getInt(MainActivity.KEY_HOME2, 1);

        if (packages1.isEmpty()) {
            setStatus("Daftar aplikasi kosong.\nIsi dulu di aplikasi utama.");
            return;
        }
        if (packages2.isEmpty()) packages2 = packages1;

        running = true;
        round = 0;
        index = 0;
        phase = PHASE_IDLE;
        extra = 0;
        updateExtraLabel();
        handler.post(stepRun);
    }

    public void stopRun(String reason) {
        running = false;
        phase = PHASE_IDLE;
        handler.removeCallbacksAndMessages(null);
        if (reason != null) setStatus(reason);
    }

    private List<Entry> currentList() {
        return round == 0 ? packages1 : packages2;
    }

    /** Maju ke app berikutnya. Mengembalikan true kalau semua putaran sudah selesai. */
    private boolean advance() {
        index++;
        if (index >= currentList().size()) {
            index = 0;
            round++;
        }
        return round >= TOTAL_ROUNDS;
    }

    private void finishRun() {
        running = false;
        phase = PHASE_IDLE;
        setStatus("Selesai (End).");
    }

    /** Dipanggil dari tombol -1 / +1 / 0 di panel. delta == 0 berarti reset. */
    private void adjust(int delta) {
        int old = extra;
        extra = (delta == 0) ? 0 : extra + delta;
        updateExtraLabel();

        // Kalau sedang menunggu loading, geser waktu tunggu yang sedang berjalan.
        if (running && phase == PHASE_LOADING) {
            homeDueAt += (extra - old) * 1000L;
            handler.removeCallbacks(homeRun);
            long wait = Math.max(0L, homeDueAt - SystemClock.uptimeMillis());
            handler.postDelayed(homeRun, wait);
        }
    }

    private void updateExtraLabel() {
        if (tvExtra == null) return;
        tvExtra.setText("Tambah jeda: " + (extra > 0 ? "+" : "") + extra + " dtk");
    }

    // 1) buka app, lalu tunggu loading
    private final Runnable stepRun = new Runnable() {
        @Override
        public void run() {
            if (!running) return;

            List<Entry> list = currentList();
            Entry e = list.get(index);
            int base = (e.sec > 0) ? e.sec : (round == 0 ? load1 : load2);
            int load = Math.max(1, base + extra);

            boolean ok = launch(e.pkg);
            setStatus("Putaran " + (round + 1) + "/" + TOTAL_ROUNDS
                    + "  •  App " + (index + 1) + "/" + list.size()
                    + "\n" + e.pkg
                    + (ok ? "\nTunggu loading " + base + (extra != 0 ? (extra > 0 ? "+" : "") + extra : "") + " dtk"
                          : "\n(tidak terpasang, dilewati)"));

            if (!ok) {
                if (advance()) {
                    finishRun();
                } else {
                    handler.postDelayed(this, 1000L);
                }
                return;
            }
            phase = PHASE_LOADING;
            homeDueAt = SystemClock.uptimeMillis() + load * 1000L;
            handler.postDelayed(homeRun, load * 1000L);
        }
    };

    // 2) tekan Home (app tetap di Recent), jeda, lanjut
    private final Runnable homeRun = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            phase = PHASE_HOME;
            performGlobalAction(GLOBAL_ACTION_HOME);
            int wait = (round == 0) ? home1 : home2;
            handler.postDelayed(nextRun, wait * 1000L);
        }
    };

    // 3) app berikutnya atau selesai
    private final Runnable nextRun = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            phase = PHASE_IDLE;
            if (advance()) {
                finishRun();
            } else {
                handler.post(stepRun);
            }
        }
    };

    private boolean launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- panel melayang

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private Button makeButton(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(11);
        b.setOnClickListener(l);
        return b;
    }

    private void showPanel() {
        if (panel != null) return;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(225, 25, 25, 35));
        bg.setCornerRadius(dp(14));
        root.setBackground(bg);

        TextView title = new TextView(this);
        title.setText("Cabang Otomatis  ⠿ (geser)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(12);
        root.addView(title);

        tvStatus = new TextView(this);
        tvStatus.setText("Siap.");
        tvStatus.setTextColor(Color.rgb(190, 220, 255));
        tvStatus.setTextSize(11);
        tvStatus.setPadding(0, dp(4), 0, dp(2));
        tvStatus.setMinWidth(dp(190));
        root.addView(tvStatus);

        tvExtra = new TextView(this);
        tvExtra.setTextColor(Color.rgb(255, 214, 120));
        tvExtra.setTextSize(11);
        tvExtra.setPadding(0, 0, 0, dp(4));
        root.addView(tvExtra);
        updateExtraLabel();

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(makeButton("Mulai", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startRun();
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        row1.addView(makeButton("Stop", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopRun("Dihentikan.");
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(makeButton("−1", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjust(-1);
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        row2.addView(makeButton("+1", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjust(1);
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        row2.addView(makeButton("0", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                adjust(0);
            }
        }), new LinearLayout.LayoutParams(0, dp(40), 1f));
        root.addView(row2);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(12);
        lp.y = dp(120);

        // geser panel lewat judul
        title.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = lp.x;
                        startY = lp.y;
                        touchX = e.getRawX();
                        touchY = e.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = startX + (int) (e.getRawX() - touchX);
                        lp.y = startY + (int) (e.getRawY() - touchY);
                        wm.updateViewLayout(panel, lp);
                        return true;
                }
                return false;
            }
        });

        panel = root;
        wm.addView(panel, lp);
    }

    private void removePanel() {
        if (panel != null && wm != null) {
            try {
                wm.removeView(panel);
            } catch (Exception ignored) {
            }
        }
        panel = null;
    }

    private void setStatus(final String text) {
        if (tvStatus != null) tvStatus.setText(text);
    }
}
