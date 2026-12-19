package com.niaz.isolate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.CrossProfileApps;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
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

import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private DevicePolicyManager dpm;
    private ComponentName admin;
    private PackageManager pm;
    private boolean inProfile;
    private UserHandle profile;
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
        inProfile = dpm.isProfileOwnerApp(getPackageName());
        if (inProfile) {
            AdminReceiver.setupForwarding(this);
        } else {
            // Proxy runs only inside the profile; disable it here so requests go straight there.
            pm.setComponentEnabledSetting(new ComponentName(this, ProxyActivity.class),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            List<UserHandle> t = getSystemService(CrossProfileApps.class).getTargetUserProfiles();
            profile = t.isEmpty() ? null : t.get(0);
        }
        buildUi();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(32), dp(8), 0);

        TextView head = new TextView(this);
        head.setTextSize(15);
        head.setPadding(dp(8), 0, dp(8), dp(8));
        root.addView(head);

        if (!inProfile && profile == null) {
            head.setText("برنامه‌ها رو داخل یه فضای جدا (نمایه کاری اندروید) اجرا کنید؛ جدا از داده‌ها و حساب‌های اصلی گوشی.");
            Button create = new Button(this);
            create.setText("ساخت فضای ایزوله");
            create.setOnClickListener(v -> {
                Intent i = new Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE);
                i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, admin);
                i.putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true);
                try { startActivityForResult(i, 1); }
                catch (Exception e) { toast("این گوشی از نمایه کاری پشتیبانی نمی‌کنه"); }
            });
            root.addView(create);
            setContentView(root);
            return;
        }

        LinearLayout btns = new LinearLayout(this);
        Button inst = new Button(this);
        inst.setText("نصب فایل APK");
        inst.setAllCaps(false);
        inst.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/vnd.android.package-archive", "application/octet-stream"});
            startActivityForResult(i, 2);
        });
        btns.addView(inst, new LinearLayout.LayoutParams(0, -2, 1));
        if (!inProfile) {
            head.setText("برنامه‌های گوشی شما. روی هر کدوم بزنید تا به فضای ایزوله کپی بشه. برنامه‌های ایزوله با نشان کیف در لانچر هستن.");
            Button enter = new Button(this);
            enter.setText("مدیریت فضای ایزوله");
            enter.setAllCaps(false);
            enter.setOnClickListener(v -> getSystemService(CrossProfileApps.class)
                    .startMainActivity(new ComponentName(this, MainActivity.class), profile));
            btns.addView(enter, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            head.setText("برنامه‌های داخل فضای ایزوله");
        }
        root.addView(btns);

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
                String l = labels.get(ai.packageName);
                ((TextView) row.getChildAt(1)).setText((l == null ? ai.packageName : l) + "\n" + sub(ai));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> actions(shown.get(pos)));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        load();
    }

    private String sub(ApplicationInfo ai) {
        if (!inProfile) return ai.packageName;
        return hidden(ai) ? "❄ فریز" : "● فعال";
    }

    private boolean hidden(ApplicationInfo ai) {
        try { return dpm.isApplicationHidden(admin, ai.packageName); } catch (Exception e) { return false; }
    }

    private void load() {
        new Thread(() -> {
            int flags = inProfile ? PackageManager.MATCH_UNINSTALLED_PACKAGES : 0;
            List<ApplicationInfo> res = pm.getInstalledApplications(flags);
            Map<String, String> lb = new HashMap<>();
            List<ApplicationInfo> keep = new ArrayList<>();
            for (ApplicationInfo ai : res) {
                if (ai.packageName.equals(getPackageName())) continue;
                if (inProfile) {
                    boolean installed = (ai.flags & ApplicationInfo.FLAG_INSTALLED) != 0;
                    if (!installed) continue;
                }
                lb.put(ai.packageName, ai.loadLabel(pm).toString());
                keep.add(ai);
            }
            Collections.sort(keep, (a, c) -> lb.get(a.packageName).compareToIgnoreCase(lb.get(c.packageName)));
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
        for (ApplicationInfo ai : all) {
            boolean sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            if (sys && !showSystem) continue;
            if (!filter.isEmpty()) {
                String l = labels.get(ai.packageName);
                if (!(l != null && l.toLowerCase().contains(filter)) && !ai.packageName.contains(filter)) continue;
            }
            shown.add(ai);
        }
        status.setText("تعداد: " + shown.size());
        adapter.notifyDataSetChanged();
    }

    private void actions(ApplicationInfo ai) {
        final String pkg = ai.packageName;
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (!inProfile) {
            opts.add("کپی به فضای ایزوله");
            acts.add(() -> {
                Intent i = new Intent(AdminReceiver.CLONE).putExtra("pkg", pkg);
                sendToProfile(i);
            });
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
                    if (inProfile) load();
                })
                .show();
    }

    private void sendToProfile(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            toast("یک بار «مدیریت فضای ایزوله» رو باز کنید و دوباره امتحان کنید");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 1) {
            toast(res == RESULT_OK ? "فضای ایزوله ساخته شد" : "ساخت لغو شد");
            recreate();
            return;
        }
        if (req == 2 && res == RESULT_OK && data != null && data.getData() != null) {
            final Uri picked = data.getData();
            if (inProfile) {
                Intent i = new Intent(this, ProxyActivity.class).setAction(AdminReceiver.INSTALL);
                i.setData(picked);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
                return;
            }
            toast("در حال آماده‌سازی فایل…");
            new Thread(() -> {
                try (InputStream in = getContentResolver().openInputStream(picked);
                     OutputStream out = new FileOutputStream(ApkProvider.file(this))) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                } catch (Exception e) {
                    runOnUiThread(() -> toast("فایل خونده نشد: " + e.getMessage()));
                    return;
                }
                runOnUiThread(() -> {
                    Intent i = new Intent(AdminReceiver.INSTALL);
                    i.setClipData(ClipData.newRawUri("apk", ApkProvider.URI));
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    sendToProfile(i);
                });
            }).start();
        }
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
        if (adapter != null && inProfile) load();
    }
}
