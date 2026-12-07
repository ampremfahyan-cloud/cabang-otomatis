package com.cabangotomatis;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    public static final String PREFS = "cabang_prefs";
    public static final String KEY_PACKAGES = "packages";
    public static final String KEY_PACKAGES2 = "packages2";
    public static final String KEY_DELAY1 = "delay1";
    public static final String KEY_DELAY2 = "delay2";
    public static final String KEY_HOME1 = "home1";
    public static final String KEY_HOME2 = "home2";

    private static final int REQ_PICK1 = 1;
    private static final int REQ_PICK2 = 2;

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
        Button btnPick1 = findViewById(R.id.btnPick1);
        Button btnPick2 = findViewById(R.id.btnPick2);

        SharedPreferences sp = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        etPackages.setText(sp.getString(KEY_PACKAGES, ""));
        etPackages2.setText(sp.getString(KEY_PACKAGES2, ""));
        etDelay1.setText(String.valueOf(sp.getInt(KEY_DELAY1, 8)));
        etDelay2.setText(String.valueOf(sp.getInt(KEY_DELAY2, 11)));
        etHome1.setText(String.valueOf(sp.getInt(KEY_HOME1, 3)));
        etHome2.setText(String.valueOf(sp.getInt(KEY_HOME2, 1)));

        btnPick1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker(REQ_PICK1, etPackages, "Pilih aplikasi putaran 1");
            }
        });

        btnPick2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openPicker(REQ_PICK2, etPackages2, "Pilih urutan putaran 2");
            }
        });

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

    private void openPicker(int req, EditText target, String title) {
        Intent i = new Intent(this, PickerActivity.class);
        i.putExtra(PickerActivity.EXTRA_CURRENT, target.getText().toString());
        i.putExtra(PickerActivity.EXTRA_TITLE, title);
        startActivityForResult(i, req);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        String res = data.getStringExtra(PickerActivity.EXTRA_RESULT);
        if (res == null) return;
        if (requestCode == REQ_PICK1) {
            etPackages.setText(res);
        } else if (requestCode == REQ_PICK2) {
            etPackages2.setText(res);
        }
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

    // =====================================================================
    // Layar pilih aplikasi: daftar semua aplikasi terpasang, ketuk untuk memilih.
    // Nomor di kanan = urutan buka (sesuai urutan ketukan).
    // =====================================================================
    public static class PickerActivity extends Activity {

        public static final String EXTRA_CURRENT = "current";
        public static final String EXTRA_RESULT = "result";
        public static final String EXTRA_TITLE = "title";

        private static class AppItem {
            String label;
            String pkg;
            ResolveInfo ri;
            Drawable icon;
        }

        private static class Holder {
            ImageView icon;
            TextView label;
            TextView pkg;
            TextView badge;
        }

        private final List<AppItem> all = new ArrayList<>();
        private final List<AppItem> shown = new ArrayList<>();
        private final List<String> selected = new ArrayList<>();
        private final Map<String, String> suffix = new HashMap<>(); // "com.x=15" -> simpan "15"
        private BaseAdapter adapter;
        private Button btnDone;
        private EditText etSearch;
        private PackageManager pm;

        private int dp(int v) {
            return (int) (v * getResources().getDisplayMetrics().density);
        }

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            pm = getPackageManager();

            String title = getIntent().getStringExtra(EXTRA_TITLE);
            setTitle(title != null ? title : "Pilih aplikasi");

            // pilihan yang sudah ada di kotak teks
            String current = getIntent().getStringExtra(EXTRA_CURRENT);
            if (current != null) {
                for (String line : current.split("\\r?\\n")) {
                    String s = line.trim();
                    if (s.isEmpty()) continue;
                    String p = s;
                    int eq = s.indexOf('=');
                    if (eq > 0) {
                        p = s.substring(0, eq).trim();
                        suffix.put(p, s.substring(eq + 1).trim());
                    }
                    if (!p.isEmpty() && !selected.contains(p)) selected.add(p);
                }
            }

            LinearLayout root = new LinearLayout(this);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(12), dp(12), dp(12), dp(12));

            etSearch = new EditText(this);
            etSearch.setHint("Cari nama atau package (mis. dakscam)");
            etSearch.setSingleLine(true);
            root.addView(etSearch, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);

            Button btnAll = new Button(this);
            btnAll.setText("Pilih semua tampil");
            btnAll.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (AppItem a : shown) {
                        if (!selected.contains(a.pkg)) selected.add(a.pkg);
                    }
                    refresh();
                }
            });
            row.addView(btnAll, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button btnClear = new Button(this);
            btnClear.setText("Kosongkan");
            btnClear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selected.clear();
                    refresh();
                }
            });
            row.addView(btnClear, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            root.addView(row);

            ListView list = new ListView(this);
            root.addView(list, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            btnDone = new Button(this);
            btnDone.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finishWithResult();
                }
            });
            root.addView(btnDone, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            setContentView(root);

            adapter = new BaseAdapter() {
                @Override
                public int getCount() {
                    return shown.size();
                }

                @Override
                public Object getItem(int i) {
                    return shown.get(i);
                }

                @Override
                public long getItemId(int i) {
                    return i;
                }

                @Override
                public View getView(int pos, View convert, ViewGroup parent) {
                    Holder h;
                    if (convert == null) {
                        h = new Holder();
                        convert = createRow(h);
                        convert.setTag(h);
                    } else {
                        h = (Holder) convert.getTag();
                    }
                    AppItem a = shown.get(pos);
                    if (a.icon == null) a.icon = a.ri.loadIcon(pm);
                    h.icon.setImageDrawable(a.icon);
                    h.label.setText(a.label);
                    h.pkg.setText(a.pkg);

                    int idx = selected.indexOf(a.pkg);
                    if (idx >= 0) {
                        h.badge.setText(String.valueOf(idx + 1));
                        h.badge.setVisibility(View.VISIBLE);
                        convert.setBackgroundColor(Color.argb(45, 33, 150, 243));
                    } else {
                        h.badge.setVisibility(View.INVISIBLE);
                        convert.setBackgroundColor(Color.TRANSPARENT);
                    }
                    return convert;
                }
            };
            list.setAdapter(adapter);

            list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
                @Override
                public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                    String p = shown.get(position).pkg;
                    if (selected.contains(p)) {
                        selected.remove(p);
                    } else {
                        selected.add(p);
                    }
                    refresh();
                }
            });

            etSearch.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void onTextChanged(CharSequence s, int a, int b, int c) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    applyFilter();
                }
            });

            refresh();
            loadApps();
        }

        private View createRow(Holder h) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));

            h.icon = new ImageView(this);
            row.addView(h.icon, new LinearLayout.LayoutParams(dp(44), dp(44)));

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(12);
            tlp.rightMargin = dp(8);

            h.label = new TextView(this);
            h.label.setTextSize(16);
            h.label.setSingleLine(true);
            h.label.setTextColor(Color.BLACK);
            texts.addView(h.label);

            h.pkg = new TextView(this);
            h.pkg.setTextSize(11);
            h.pkg.setSingleLine(true);
            h.pkg.setTextColor(Color.GRAY);
            texts.addView(h.pkg);
            row.addView(texts, tlp);

            h.badge = new TextView(this);
            h.badge.setGravity(Gravity.CENTER);
            h.badge.setTextColor(Color.WHITE);
            h.badge.setTextSize(13);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(Color.rgb(33, 150, 243));
            h.badge.setBackground(bg);
            row.addView(h.badge, new LinearLayout.LayoutParams(dp(30), dp(30)));

            return row;
        }

        private void loadApps() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> infos = pm.queryIntentActivities(i, 0);
                    final List<AppItem> tmp = new ArrayList<>();
                    Set<String> seen = new HashSet<>();
                    for (ResolveInfo ri : infos) {
                        String p = ri.activityInfo.packageName;
                        if (p.equals(getPackageName()) || !seen.add(p)) continue;
                        AppItem a = new AppItem();
                        a.pkg = p;
                        a.ri = ri;
                        a.label = String.valueOf(ri.loadLabel(pm));
                        tmp.add(a);
                    }
                    Collections.sort(tmp, new java.util.Comparator<AppItem>() {
                        @Override
                        public int compare(AppItem x, AppItem y) {
                            int c = x.label.compareToIgnoreCase(y.label);
                            return c != 0 ? c : x.pkg.compareTo(y.pkg);
                        }
                    });
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            all.clear();
                            all.addAll(tmp);
                            applyFilter();
                        }
                    });
                }
            }).start();
        }

        private void applyFilter() {
            String q = etSearch.getText().toString().trim().toLowerCase();
            shown.clear();
            for (AppItem a : all) {
                if (q.isEmpty()
                        || a.label.toLowerCase().contains(q)
                        || a.pkg.toLowerCase().contains(q)) {
                    shown.add(a);
                }
            }
            refresh();
        }

        private void refresh() {
            if (adapter != null) adapter.notifyDataSetChanged();
            btnDone.setText("Selesai (" + selected.size() + " dipilih)");
        }

        private void finishWithResult() {
            StringBuilder sb = new StringBuilder();
            for (String p : selected) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(p);
                String s = suffix.get(p);
                if (s != null && !s.isEmpty()) sb.append('=').append(s);
            }
            Intent r = new Intent();
            r.putExtra(EXTRA_RESULT, sb.toString());
            setResult(RESULT_OK, r);
            finish();
        }
    }
}
