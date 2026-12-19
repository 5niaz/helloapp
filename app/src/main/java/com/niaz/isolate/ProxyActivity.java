package com.niaz.isolate;

import android.app.Activity;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;

/** Runs inside the isolated profile: clones an app or installs an APK. */
public class ProxyActivity extends Activity {
    private static final String RESULT = "com.niaz.isolate.INSTALL_RESULT";
    private BroadcastReceiver receiver;
    private TextView msg;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
        if (!dpm.isProfileOwnerApp(getPackageName())) { finish(); return; }
        msg = new TextView(this);
        msg.setPadding(60, 60, 60, 60);
        msg.setTextSize(16);
        setContentView(msg);
        setFinishOnTouchOutside(false);

        Intent in = getIntent();
        String action = in.getAction();
        if (AdminReceiver.CLONE.equals(action)) {
            String pkg = in.getStringExtra("pkg");
            boolean ok = false;
            try { ok = dpm.installExistingPackage(AdminReceiver.comp(this), pkg); } catch (Exception ignored) {}
            if (ok) {
                try { dpm.setApplicationHidden(AdminReceiver.comp(this), pkg, false); } catch (Exception ignored) {}
            }
            Toast.makeText(this, ok ? "به فضای ایزوله اضافه شد ✓" : "اضافه نشد", Toast.LENGTH_LONG).show();
            finish();
        } else if (AdminReceiver.INSTALL.equals(action)) {
            Uri uri = in.getData();
            ClipData cd = in.getClipData();
            if (uri == null && cd != null && cd.getItemCount() > 0) uri = cd.getItemAt(0).getUri();
            if (uri == null) { finish(); return; }
            msg.setText("در حال نصب در فضای ایزوله…");
            install(uri);
        } else {
            finish();
        }
    }

    private void install(Uri uri) {
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (confirm != null) startActivity(confirm);
                } else if (st == PackageInstaller.STATUS_SUCCESS) {
                    Toast.makeText(c, "نصب شد ✓", Toast.LENGTH_LONG).show();
                    finish();
                } else {
                    String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                    Toast.makeText(c, "نصب نشد: " + m, Toast.LENGTH_LONG).show();
                    finish();
                }
            }
        };
        IntentFilter f = new IntentFilter(RESULT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, f);

        final Uri src = uri;
        new Thread(() -> {
            try {
                PackageInstaller pi = getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams sp =
                        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                int sid = pi.createSession(sp);
                PackageInstaller.Session ses = pi.openSession(sid);
                try (InputStream is = getContentResolver().openInputStream(src);
                     OutputStream out = ses.openWrite("base.apk", 0, -1)) {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = is.read(buf)) > 0) out.write(buf, 0, r);
                    ses.fsync(out);
                }
                Intent cb = new Intent(RESULT).setPackage(getPackageName());
                PendingIntent p = PendingIntent.getBroadcast(this, sid, cb,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                ses.commit(p.getIntentSender());
                ses.close();
            } catch (Exception e) {
                runOnUiThread(() -> {
                    Toast.makeText(this, "خطا در نصب: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (receiver != null) try { unregisterReceiver(receiver); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
