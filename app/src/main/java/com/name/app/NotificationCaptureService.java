package com.example.webviewapp;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.preference.PreferenceManager;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

/** Notification access is inactive until the user enables it in Android Settings. */
public class NotificationCaptureService extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        CharSequence title = sbn.getNotification().extras.getCharSequence("android.title");
        CharSequence body = sbn.getNotification().extras.getCharSequence("android.text");
        try {
            JSONObject item = new JSONObject();
            item.put("package", sbn.getPackageName());
            item.put("title", title == null ? "" : title.toString());
            item.put("text", body == null ? "" : body.toString());
            item.put("time", sbn.getPostTime());
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
            JSONArray items;
            try { items = new JSONArray(prefs.getString("ero_notifications", "[]")); }
            catch (Exception e) { items = new JSONArray(); }
            items.put(item);
            while (items.length() > 100) items.remove(0);
            prefs.edit().putString("ero_notifications", items.toString()).apply();
        } catch (Exception ignored) { }
    }
}
