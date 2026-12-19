package com.niaz.isolate;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

public class AdminReceiver extends DeviceAdminReceiver {
    public static final String CLONE = "com.niaz.isolate.CLONE";
    public static final String INSTALL = "com.niaz.isolate.INSTALL";

    public static ComponentName comp(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    /** Lets the personal side send CLONE / INSTALL requests into the profile. */
    public static void setupForwarding(Context c) {
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            IntentFilter f = new IntentFilter();
            f.addAction(CLONE);
            f.addAction(INSTALL);
            f.addCategory(Intent.CATEGORY_DEFAULT);
            dpm.addCrossProfileIntentFilter(comp(c), f, DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED);
        } catch (Exception ignored) {}
    }

    @Override
    public void onProfileProvisioningComplete(Context c, Intent intent) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        ComponentName a = comp(c);
        dpm.setProfileName(a, "ایزوله");
        setupForwarding(c);
        dpm.setProfileEnabled(a);
    }
}
