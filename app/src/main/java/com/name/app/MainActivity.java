package com.example.webviewapp;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.Telephony;
import android.provider.OpenableColumns;
import android.provider.DocumentsContract;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.preference.PreferenceManager;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {
    private WebView webView;
    private DeviceDatabase deviceDatabase;
    private static final int REQ_SMS = 5101;
    private static final int REQ_CALLS = 5102;
    private static final int REQ_FILES = 5103;
    private static final int REQ_NOTIFICATIONS = 5104;
    private static final int REQ_FOLDERS = 5105;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        deviceDatabase = new DeviceDatabase(this);
        WebView.setWebContentsDebuggingEnabled(false);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new EROBridge(), "EROAndroid");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url != null && (url.startsWith("file:///android_asset/") || url.startsWith("https://") || url.startsWith("http://"))) {
                    view.loadUrl(url);
                    return true;
                }
                return false;
            }
            @Override public void onReceivedError(WebView view, android.webkit.WebResourceRequest request, android.webkit.WebResourceError error) {
                super.onReceivedError(view, request, error);
                android.util.Log.e("ERO-WebView", String.valueOf(error.getDescription()));
            }
        });
        webView.loadUrl("file:///android_asset/index.html");
        updateSystemBars();
        promptForAdminOnFirstLaunch();
    }

    public class EROBridge {
        @JavascriptInterface public String version() { return "1.1"; }

        @JavascriptInterface public boolean dbPut(String name, String value) { return deviceDatabase.put(name, value); }
        @JavascriptInterface public String dbGet(String name) { String v=deviceDatabase.get(name); return v==null?"":v; }
        @JavascriptInterface public boolean dbDelete(String name) { return deviceDatabase.delete(name); }
        @JavascriptInterface public String getDatabaseInfo() {
            JSONObject o=new JSONObject(); try { o.put("name","index.db"); o.put("engine","SQLite"); o.put("count",deviceDatabase.count()); } catch(Exception ignored){} return o.toString();
        }
        @JavascriptInterface public boolean isDeviceAdminActive() {
            DevicePolicyManager dpm=(DevicePolicyManager)getSystemService(DEVICE_POLICY_SERVICE);
            ComponentName admin=new ComponentName(MainActivity.this, DeviceAdminReceiver.class); return dpm!=null && dpm.isAdminActive(admin);
        }
        @JavascriptInterface public void requestDeviceAdmin() {
            runOnUiThread(() -> {
                ComponentName admin=new ComponentName(MainActivity.this, DeviceAdminReceiver.class);
                Intent intent=new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
                intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Activate Device Manager administrator access to enable approved device-management policies. You can deactivate it in Android settings.");
                startActivity(intent);
            });
        }
        @JavascriptInterface public void openDeviceAdminSettings() {
            runOnUiThread(() -> startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)));
        }

        // NotificationListenerService runs without a persistent foreground-service notification.

        @JavascriptInterface public void openNotificationAccessSettings() {
            runOnUiThread(() -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")));
        }

        @JavascriptInterface public String readNotifications() {
            String saved = deviceDatabase.get("notifications.history");
            return saved == null ? "[]" : saved;
        }

        @JavascriptInterface public boolean setNotificationCaptureEnabled(boolean enabled) {
            PreferenceManager.getDefaultSharedPreferences(MainActivity.this).edit()
                    .putBoolean("ero_notification_capture_enabled", enabled).apply();
            deviceDatabase.put("settings.notification_capture_enabled", String.valueOf(enabled));
            return true;
        }

        @JavascriptInterface public boolean isNotificationCaptureEnabled() {
            return PreferenceManager.getDefaultSharedPreferences(MainActivity.this)
                    .getBoolean("ero_notification_capture_enabled", true);
        }

        @JavascriptInterface public String getBackendEndpoint() {
            return PreferenceManager.getDefaultSharedPreferences(MainActivity.this)
                    .getString("ero_backend_endpoint", "");
        }

        @JavascriptInterface public boolean setBackendEndpoint(String endpoint) {
            if (endpoint == null || !endpoint.trim().startsWith("https://")) return false;
            try {
                java.net.URI parsed = new java.net.URI(endpoint.trim());
                if (parsed.getHost() == null) return false;
                PreferenceManager.getDefaultSharedPreferences(MainActivity.this).edit()
                        .putString("ero_backend_endpoint", endpoint.trim()).apply();
                deviceDatabase.put("settings.backend_endpoint", endpoint.trim());
                return true;
            } catch (Exception e) { return false; }
        }

        @JavascriptInterface public boolean setNotificationSyncEnabled(boolean enabled) {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(MainActivity.this);
            if (enabled && prefs.getString("ero_backend_endpoint", "").trim().isEmpty()) return false;
            prefs.edit().putBoolean("ero_sync_enabled", enabled).apply();
            deviceDatabase.put("settings.notification_sync_enabled", String.valueOf(enabled));
            if (enabled) schedulePendingNotificationSync();
            return true;
        }

        @JavascriptInterface public boolean isNotificationSyncEnabled() {
            return PreferenceManager.getDefaultSharedPreferences(MainActivity.this)
                    .getBoolean("ero_sync_enabled", false);
        }

        @JavascriptInterface public String getNotificationSyncStatus() {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(MainActivity.this);
            JSONObject status = new JSONObject();
            try {
                JSONArray queue = new JSONArray(prefs.getString("ero_sync_queue", "[]"));
                status.put("queued", queue.length());
                status.put("enabled", prefs.getBoolean("ero_sync_enabled", false));
                status.put("endpointConfigured", !prefs.getString("ero_backend_endpoint", "").trim().isEmpty());
                status.put("lastSyncTime", prefs.getLong("ero_last_sync_time", 0));
                status.put("lastSyncCount", prefs.getInt("ero_last_sync_count", 0));
            } catch (Exception ignored) { }
            return status.toString();
        }

        @JavascriptInterface public void requestSmsPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS);
            });
        }

        @JavascriptInterface public void requestCallLogPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.READ_CALL_LOG}, REQ_CALLS);
            });
        }

        @JavascriptInterface public String readSms(int limit) {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED)
                return permissionError("READ_SMS permission not granted");
            JSONArray result = new JSONArray();
            Cursor cursor = null;
            try {
                cursor = getContentResolver().query(Telephony.Sms.CONTENT_URI,
                        new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE},
                        null, null, Telephony.Sms.DATE + " DESC");
                int count = 0, max = Math.max(1, Math.min(limit, 100));
                while (cursor != null && cursor.moveToNext() && count++ < max) {
                    JSONObject row = new JSONObject();
                    row.put("address", cursor.getString(0)); row.put("body", cursor.getString(1));
                    row.put("date", cursor.getLong(2)); row.put("type", cursor.getInt(3)); result.put(row);
                }
            } catch (Exception e) { return permissionError(e.getMessage()); }
            finally { if (cursor != null) cursor.close(); }
            return result.toString();
        }

        @JavascriptInterface public String readCallLog(int limit) {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
                return permissionError("READ_CALL_LOG permission not granted");
            JSONArray result = new JSONArray(); Cursor cursor = null;
            try {
                cursor = getContentResolver().query(CallLog.Calls.CONTENT_URI,
                        new String[]{CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME},
                        null, null, CallLog.Calls.DATE + " DESC");
                int count = 0, max = Math.max(1, Math.min(limit, 100));
                while (cursor != null && cursor.moveToNext() && count++ < max) {
                    JSONObject row = new JSONObject(); row.put("number", cursor.getString(0));
                    row.put("type", cursor.getInt(1)); row.put("date", cursor.getLong(2));
                    row.put("duration", cursor.getLong(3)); row.put("name", cursor.getString(4)); result.put(row);
                }
            } catch (Exception e) { return permissionError(e.getMessage()); }
            finally { if (cursor != null) cursor.close(); }
            return result.toString();
        }

        @JavascriptInterface public void openFilePicker() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(intent, REQ_FILES);
            });
        }

        @JavascriptInterface public void openFolderPicker() {
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                startActivityForResult(intent, REQ_FOLDERS);
            });
        }

        @JavascriptInterface public String listFolder(String treeUriText) {
            JSONArray result = new JSONArray();
            Cursor cursor = null;
            try {
                Uri treeUri = Uri.parse(treeUriText);
                String documentId = DocumentsContract.getTreeDocumentId(treeUri);
                Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
                cursor = getContentResolver().query(childrenUri,
                        new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
                while (cursor != null && cursor.moveToNext() && result.length() < 500) {
                    String childId = cursor.getString(0);
                    JSONObject item = new JSONObject();
                    item.put("name", cursor.getString(1));
                    item.put("mimeType", cursor.getString(2));
                    item.put("uri", DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString());
                    item.put("isDirectory", DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(2)));
                    result.put(item);
                }
            } catch (Exception e) { return permissionError(e.getMessage()); }
            finally { if (cursor != null) cursor.close(); }
            return result.toString();
        }

        @JavascriptInterface public String readSelectedFile(String uriText) {
            if (uriText == null) return permissionError("Missing file URI");
            InputStream input = null;
            try {
                Uri uri = Uri.parse(uriText);
                input = getContentResolver().openInputStream(uri);
                if (input == null) return permissionError("Unable to open selected file");
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192]; int read; int total = 0;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > 5 * 1024 * 1024) return permissionError("File exceeds the 5 MB bridge limit");
                    output.write(buffer, 0, read);
                }
                JSONObject result = new JSONObject();
                result.put("uri", uriText);
                result.put("mimeType", getContentResolver().getType(uri));
                result.put("base64", Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP));
                return result.toString();
            } catch (Exception e) { return permissionError(e.getMessage()); }
            finally { try { if (input != null) input.close(); } catch (Exception ignored) { } }
        }

        @JavascriptInterface public void openAppNotificationSettings() {
            runOnUiThread(() -> {
                Intent intent = new Intent("android.settings.APP_NOTIFICATION_SETTINGS");
                intent.putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
                startActivity(intent);
            });
        }
    }


    /** Android must show its own approval screen; the app cannot self-activate admin access. */
    private void promptForAdminOnFirstLaunch() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (prefs.getBoolean("device_admin_prompted", false)) return;
        prefs.edit().putBoolean("device_admin_prompted", true).apply();
        webView.postDelayed(() -> {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
            ComponentName admin = new ComponentName(this, DeviceAdminReceiver.class);
            if (dpm != null && !dpm.isAdminActive(admin)) {
                Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin);
                intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Approve Device Manager administrator access to enable its listed device-management policy. You can deactivate it later in Android settings.");
                startActivity(intent);
            }
        }, 900);
    }

    private void schedulePendingNotificationSync() {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED).build();
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(NotificationSyncWorker.class)
                .setConstraints(constraints).build();
        WorkManager.getInstance(getApplicationContext()).enqueueUniqueWork(
                "ero-notification-event-sync", ExistingWorkPolicy.APPEND_OR_REPLACE, work);
    }

    private String permissionError(String message) {
        JSONObject error = new JSONObject();
        try { error.put("error", message == null ? "Access unavailable" : message); }
        catch (Exception ignored) { }
        return error.toString();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null || webView == null) return;
        if (requestCode == REQ_FOLDERS && data.getData() != null) {
            Uri treeUri = data.getData();
            try { getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
            catch (Exception ignored) { }
            JSONObject folder = new JSONObject();
            try { folder.put("uri", treeUri.toString()); folder.put("name", treeUri.getLastPathSegment()); }
            catch (Exception ignored) { }
            webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('ero-folder-selected',{detail:" + folder.toString() + "}));", null);
            return;
        }
        if (requestCode != REQ_FILES) return;
        JSONArray files = new JSONArray();
        try {
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) addPickedFile(files, data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) addPickedFile(files, data.getData());
        } catch (Exception ignored) { }
        webView.evaluateJavascript("window.dispatchEvent(new CustomEvent('ero-files-selected',{detail:" + files.toString() + "}));", null);
    }

    private void addPickedFile(JSONArray files, Uri uri) throws Exception {
        if (uri == null) return;
        try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (Exception ignored) { }
        JSONObject item = new JSONObject();
        item.put("uri", uri.toString());
        String displayName = uri.getLastPathSegment() == null ? "Selected file" : uri.getLastPathSegment();
        Cursor nameCursor = null;
        try {
            nameCursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (nameCursor != null && nameCursor.moveToFirst()) displayName = nameCursor.getString(0);
        } catch (Exception ignored) { }
        finally { if (nameCursor != null) nameCursor.close(); }
        item.put("name", displayName);
        files.put(item);
    }

    private void updateSystemBars() {
        Window window = getWindow();
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(!dark); controller.setAppearanceLightNavigationBars(!dark);
            window.setStatusBarColor(dark ? Color.BLACK : Color.WHITE);
            window.setNavigationBarColor(dark ? Color.BLACK : Color.WHITE);
        }
    }
    @Override public void onConfigurationChanged(Configuration newConfig) { super.onConfigurationChanged(newConfig); updateSystemBars(); }
    @Override public void onBackPressed() { if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed(); }
}
