package com.niaz.isolate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.CrossProfileApps;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.app.PendingIntent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import java.io.InputStream;
import java.io.OutputStream;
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
    private int mode = 0; // 0 all, 1 isolated, 2 my phone apps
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
        if (req == 2) {
            if (res == RESULT_OK && data != null && data.getData() != null) installApk(data.getData());
            return;
        }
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

        Button inst = new Button(this);
        inst.setText("نصب فایل APK در فضای ایزوله");
        inst.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/vnd.android.package-archive");
            try { startActivityForResult(i, 2); } catch (Exception e) {
                i.setType("*/*");
                startActivityForResult(i, 2);
            }
        });
        root.addView(inst);

        LinearLayout tabs = new LinearLayout(this);
        String[] names = {"همه", "داخل ایزوله", "برنامه‌های گوشی من"};
        final Button[] tb = new Button[3];
        for (int k = 0; k < 3; k++) {
            final int m = k;
            tb[k] = new Button(this);
            tb[k].setText(names[k]);
            tb[k].setTextSize(12);
            tb[k].setAllCaps(false);
            tb[k].setOnClickListener(v -> {
                mode = m;
                for (int j = 0; j < 3; j++) tb[j].setAlpha(j == m ? 1f : 0.5f);
                applyFilter();
            });
            tb[k].setAlpha(k == 0 ? 1f : 0.5f);
            tabs.addView(tb[k], new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(tabs);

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
            if (mode == 1 && !installed(ai)) continue;
            if (mode == 2 && installed(ai)) continue;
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
            opts.add("افزودن آیکون به صفحه اصلی گوشی");
            acts.add(() -> pinIcon(ai));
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

    private void installApk(Uri uri) {
        toast("در حال نصب…");
        new Thread(() -> {
            try {
                PackageInstaller pi = pm.getPackageInstaller();
                PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                int sid = pi.createSession(sp);
                PackageInstaller.Session ses = pi.openSession(sid);
                try (InputStream in = getContentResolver().openInputStream(uri);
                     OutputStream out = ses.openWrite("base.apk", 0, -1)) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                    ses.fsync(out);
                }
                Intent cb = new Intent(this, InstallReceiver.class);
                PendingIntent p = PendingIntent.getBroadcast(this, sid, cb,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                ses.commit(p.getIntentSender());
                ses.close();
            } catch (Exception e) {
                runOnUiThread(() -> toast("خطا در نصب: " + e.getMessage()));
            }
        }).start();
    }

    private void pinIcon(ApplicationInfo ai) {
        Intent launch = pm.getLaunchIntentForPackage(ai.packageName);
        if (launch == null) { toast("این برنامه صفحه اجرا نداره"); return; }
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) { toast("لانچر شما پشتیبانی نمی‌کنه"); return; }
        Drawable d = ai.loadIcon(pm);
        int size = dp(96);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        d.setBounds(0, 0, size, size);
        d.draw(cv);
        launch.setAction(Intent.ACTION_MAIN);
        ShortcutInfo si = new ShortcutInfo.Builder(this, "app_" + ai.packageName)
                .setShortLabel(labels.get(ai.packageName))
                .setIcon(Icon.createWithBitmap(bmp))
                .setIntent(launch)
                .build();
        sm.requestPinShortcut(si, null);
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
