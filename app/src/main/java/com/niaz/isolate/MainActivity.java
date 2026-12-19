package com.niaz.isolate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.CrossProfileApps;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.UserHandle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private PackageManager pm;
    private final List<ApplicationInfo> all = new ArrayList<>();
    private final List<ApplicationInfo> shown = new ArrayList<>();
    private final Map<String, String> labels = new HashMap<>();
    private ArrayAdapter<ApplicationInfo> adapter;
    private boolean showSystem = false;
    private String filter = "";
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dpm = getSystemService(DevicePolicyManager.class);
        admin = AdminReceiver.comp(this);
        pm = getPackageManager();
        if (dpm.isProfileOwnerApp(getPackageName())) profileUi();
        else mainUi();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    // ---------- main (personal) side ----------
    private void mainUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(48), dp(24), dp(24));
        TextView t = new TextView(this);
        t.setTextSize(16);
        Button btn = new Button(this);
        CrossProfileApps cpa = getSystemService(CrossProfileApps.class);
        List<UserHandle> targets = cpa.getTargetUserProfiles();
        if (!targets.isEmpty()) {
            t.setText("فضای ایزوله ساخته شده.\nبرنامه‌های داخلش در تب «کاری» لانچر نمایش داده می‌شن.\n\nبرای حذف کامل: تنظیمات ← حساب‌ها ← حذف نمایه کاری");
            btn.setText("ورود به فضای ایزوله");
            final UserHandle u = targets.get(0);
            btn.setOnClickListener(v -> cpa.startMainActivity(new ComponentName(this, MainActivity.class), u));
        } else {
            t.setText("برنامه‌ها رو داخل یه فضای جدا (نمایه کاری اندروید) اجرا کنید؛ جدا از داده‌ها و حساب‌های اصلی گوشی.");
            btn.setText("ساخت فضای ایزوله");
            btn.setOnClickListener(v -> {
                Intent i = new Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE);
                i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin);
                i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true);
                try {
                    startActivityForResult(i, 1);
                } catch (Exception e) {
                    Toast.makeText(this, "این گوشی از نمایه کاری پشتیبانی نمی‌کنه", Toast.LENGTH_LONG).show();
                }
            });
        }
        root.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(24);
        root.addView(btn, lp);
        setContentView(root);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1) {
            Toast.makeText(this, res == RESULT_OK ? "فضای ایزوله ساخته شد" : "ساخت لغو شد", Toast.LENGTH_SHORT).show();
            recreate();
        }
    }

    // ---------- inside the isolated profile ----------
    private void profileUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(32), dp(8), 0);

        EditText search = new EditText(this);
        search.setHint("جستجو");
        search.setSingleLine(true);
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable e) { filter = e.toString().toLowerCase(); applyFilter(); }
        });
        root.addView(search);

        CheckBox sys = new CheckBox(this);
        sys.setText("نمایش برنامه‌های سیستمی");
        sys.setOnCheckedChangeListener((v, c) -> { showSystem = c; applyFilter(); });
        root.addView(sys);

        status = new TextView(this);
        status.setText("در حال بارگذاری…");
        status.setPadding(dp(8), dp(4), dp(8), dp(4));
        root.addView(status);

        ListView list = new ListView(this);
        adapter = new ArrayAdapter<ApplicationInfo>(this, 0, shown) {
            @Override
            public View getView(int pos, View cv, ViewGroup parent) {
                LinearLayout row = (LinearLayout) cv;
                if (row == null) {
                    row = new LinearLayout(getContext());
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(8), dp(8), dp(8), dp(8));
                    ImageView iv = new ImageView(getContext());
                    row.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));
                    TextView tv = new TextView(getContext());
                    tv.setPadding(dp(12), 0, dp(12), 0);
                    row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
                }
                ApplicationInfo ai = getItem(pos);
                ((ImageView) row.getChildAt(0)).setImageDrawable(ai.loadIcon(pm));
                ((TextView) row.getChildAt(1)).setText(labels.get(ai.packageName) + "\n" + stateText(ai));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> actions(shown.get(pos)));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        load();
    }

    private boolean installed(ApplicationInfo ai) {
        return (ai.flags & ApplicationInfo.FLAG_INSTALLED) != 0;
    }

    private boolean hidden(ApplicationInfo ai) {
        try { return dpm.isApplicationHidden(admin, ai.packageName); } catch (Exception e) { return false; }
    }

    private String stateText(ApplicationInfo ai) {
        if (!installed(ai)) return "نصب نشده";
        return hidden(ai) ? "❄ فریز" : "● فعال در فضای ایزوله";
    }

    private void load() {
        new Thread(() -> {
            List<ApplicationInfo> res = pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES);
            Map<String, String> lb = new HashMap<>();
            List<ApplicationInfo> keep = new ArrayList<>();
            for (ApplicationInfo ai : res) {
                if (ai.packageName.equals(getPackageName())) continue;
                lb.put(ai.packageName, ai.loadLabel(pm).toString());
                keep.add(ai);
            }
            Collections.sort(keep, (a, c) -> {
                boolean ia = installed(a), ic = installed(c);
                if (ia != ic) return ia ? -1 : 1;
                return lb.get(a.packageName).compareToIgnoreCase(lb.get(c.packageName));
            });
            runOnUiThread(() -> {
                labels.clear(); labels.putAll(lb);
                all.clear(); all.addAll(keep);
                applyFilter();
            });
        }).start();
    }

    private void applyFilter() {
        if (adapter == null) return;
        shown.clear();
        int n = 0;
        for (ApplicationInfo ai : all) {
            if (installed(ai)) n++;
            boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (sys && !showSystem) continue;
            if (!filter.isEmpty()) {
                String l = labels.get(ai.packageName);
                if (!(l != null && l.toLowerCase().contains(filter)) && !ai.packageName.contains(filter)) continue;
            }
            shown.add(ai);
        }
        status.setText("برنامه‌ها: " + shown.size());
        adapter.notifyDataSetChanged();
    }

    private void actions(ApplicationInfo ai) {
        final String pkg = ai.packageName;
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (!installed(ai)) {
            opts.add("نصب در فضای ایزوله");
            acts.add(() -> toast(dpm.installExistingPackage(admin, pkg) ? "نصب شد" : "نصب نشد"));
        } else if (hidden(ai)) {
            opts.add("خارج کردن از فریز");
            acts.add(() -> dpm.setApplicationHidden(admin, pkg, false));
            opts.add("حذف از فضای ایزوله");
            acts.add(() -> { dpm.setApplicationHidden(admin, pkg, false); uninstall(pkg); });
        } else {
            opts.add("اجرا");
            acts.add(() -> {
                Intent i = pm.getLaunchIntentForPackage(pkg);
                if (i != null) startActivity(i); else toast("این برنامه صفحه اجرا نداره");
            });
            opts.add("فریز (غیرفعال موقت)");
            acts.add(() -> dpm.setApplicationHidden(admin, pkg, true));
            opts.add("حذف از فضای ایزوله");
            acts.add(() -> uninstall(pkg));
        }
        new AlertDialog.Builder(this)
                .setTitle(labels.get(pkg))
                .setItems(opts.toArray(new String[0]), (d, w) -> {
                    try { acts.get(w).run(); } catch (Exception e) { toast("خطا: " + e.getMessage()); }
                    load();
                })
                .show();
    }

    private void uninstall(String pkg) {
        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) load();
    }
}
