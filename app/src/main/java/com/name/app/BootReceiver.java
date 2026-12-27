package com.example.webviewapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.preference.PreferenceManager;

/** Restarts only a background service the user previously enabled. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        boolean enabled = PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("ero_background_enabled", false);
        if (!enabled) return;
        Intent service = new Intent(context, BackgroundMonitorService.class);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (Exception ignored) {
            // Android may defer startup under battery or manufacturer restrictions.
        }
    }
}
