package com.example.webviewapp;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.preference.PreferenceManager;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

/** Receives notifications only after the device owner enables Android notification access. */
public class NotificationCaptureService extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (!prefs.getBoolean("ero_notification_capture_enabled", true)) return;
        CharSequence title = sbn.getNotification().extras.getCharSequence("android.title");
        CharSequence body = sbn.getNotification().extras.getCharSequence("android.text");
        try {
            JSONObject item = new JSONObject();
            item.put("eventId", sbn.getKey() + ":" + sbn.getPostTime());
            item.put("package", sbn.getPackageName());
            item.put("title", title == null ? "" : title.toString());
            item.put("text", body == null ? "" : body.toString());
            item.put("time", sbn.getPostTime());
            JSONArray history = readArray(prefs, "ero_notifications");
            history.put(item);
            while (history.length() > 300) history.remove(0);
            prefs.edit().putString("ero_notifications", history.toString()).apply();
            new DeviceDatabase(this).put("notifications.history", history.toString());

            // Queue event-driven synchronization only when the owner configured and enabled it.
            if (prefs.getBoolean("ero_sync_enabled", false)
                    && !prefs.getString("ero_backend_endpoint", "").trim().isEmpty()) {
                JSONArray queue = readArray(prefs, "ero_sync_queue");
                queue.put(item);
                while (queue.length() > 500) queue.remove(0);
                prefs.edit().putString("ero_sync_queue", queue.toString()).apply();
                new DeviceDatabase(this).put("notifications.sync_queue", queue.toString());
                Constraints constraints = new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED).build();
                OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(NotificationSyncWorker.class)
                        .setConstraints(constraints).build();
                WorkManager.getInstance(getApplicationContext()).enqueueUniqueWork(
                        "ero-notification-event-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, work);
            }
        } catch (Exception e) {
            android.util.Log.e("DeviceManager-Notifications", "Could not store notification event", e);
        }
    }

    private JSONArray readArray(SharedPreferences prefs, String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
}
