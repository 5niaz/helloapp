package com.niaz.isolate;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

public class AdminReceiver extends DeviceAdminReceiver {
    public static ComponentName comp(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    @Override
    public void onProfileProvisioningComplete(Context c, Intent intent) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        ComponentName a = comp(c);
        dpm.setProfileName(a, "ایزوله");
        dpm.setProfileEnabled(a);
    }
}
