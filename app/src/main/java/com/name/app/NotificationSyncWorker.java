package com.example.webviewapp;

import android.content.Context;
import android.preference.PreferenceManager;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Sends only user-authorized notification events to an explicitly configured HTTPS endpoint. */
public class NotificationSyncWorker extends Worker {
    public NotificationSyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull @Override public Result doWork() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        if (!prefs.getBoolean("ero_sync_enabled", false)) return Result.success();
        String endpoint = prefs.getString("ero_backend_endpoint", "").trim();
        if (!endpoint.startsWith("https://")) return Result.success();
        JSONArray queue;
        try { queue = new JSONArray(prefs.getString("ero_sync_queue", "[]")); }
        catch (Exception e) { queue = new JSONArray(); }
        if (queue.length() == 0) return Result.success();

        HttpURLConnection connection = null;
        try {
            JSONObject payload = new JSONObject();
            payload.put("source", "Device Manager");
            payload.put("eventType", "notification_batch");
            payload.put("sentAt", System.currentTimeMillis());
            payload.put("events", queue);
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            byte[] body = payload.toString().getBytes("UTF-8");
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(body); }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) return code >= 500 ? Result.retry() : Result.failure();

            // Remove only the batch sent; newer events remain queued for the next run.
            synchronized (NotificationSyncWorker.class) {
                JSONArray current;
                try { current = new JSONArray(prefs.getString("ero_sync_queue", "[]")); }
                catch (Exception e) { current = new JSONArray(); }
                JSONArray remaining = new JSONArray();
                for (int i = queue.length(); i < current.length(); i++) remaining.put(current.get(i));
                prefs.edit().putString("ero_sync_queue", remaining.toString())
                        .putLong("ero_last_sync_time", System.currentTimeMillis())
                        .putInt("ero_last_sync_count", queue.length()).apply();
                new DeviceDatabase(getApplicationContext()).put("notifications.sync_queue", remaining.toString());
            }
            return Result.success();
        } catch (Exception e) {
            android.util.Log.w("DeviceManager-Sync", "Notification sync will retry", e);
            return Result.retry();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
