# ERO Android WebView project

This project retains the original WebView application and adds an explicit, user-controlled Android integration layer.

## JavaScript bridge

The bridge is exposed to the local WebView as `EROAndroid`:

```javascript
// Background operation (shows a persistent Android notification).
EROAndroid.startBackgroundService();
EROAndroid.stopBackgroundService();
const enabled = EROAndroid.isBackgroundServiceEnabled();

// Notifications: the user must first enable ERO under Android
// Settings > Special app access > Notification access.
EROAndroid.openNotificationAccessSettings();
const notifications = JSON.parse(EROAndroid.readNotifications());

// SMS and call history: request permission before reading.
EROAndroid.requestSmsPermission();
const sms = JSON.parse(EROAndroid.readSms(50));
EROAndroid.requestCallLogPermission();
const calls = JSON.parse(EROAndroid.readCallLog(50));

// User chooses files/folders through Android's system document picker.
EROAndroid.openFilePicker();
window.addEventListener('ero-files-selected', event => {
  console.log('User-selected files:', event.detail);
});
const folder = await ANDROID.selectFolder();
const children = folder ? ANDROID.listFolder(folder.uri) : [];
```

`readSms` and `readCallLog` return JSON arrays when permission is granted, or a JSON object containing `error` when access is unavailable. The maximum number of returned records is capped at 100. Notification history is retained locally with a maximum of 100 entries. File and folder selection uses Android's Storage Access Framework; the app does not receive unrestricted access to the device's storage. Selected file content can be read through `readFile(uri)` up to 5 MB per file, and selected folder children can be listed through `listFolder(uri)`.

## Background behavior and limits

- Background operation is off until the user explicitly enables it from the app by calling `startBackgroundService()`.
- While enabled, Android displays an ongoing foreground-service notification.
- After a device reboot, the boot receiver restarts the service only if the user previously enabled it.
- Android battery management and manufacturer-specific restrictions can delay or stop background work. A force-stopped app cannot automatically restart until the user launches it again.
- The service does not silently upload or forward device content. The WebView reads data on demand through the bridge.
- Notification access must be separately granted in Android Settings. SMS and call-log access require Android runtime permissions and may be restricted by Google Play policy. This project is intended for appropriate, user-authorized distribution.

## Build

Use the included Gradle wrapper and GitHub Actions workflow. The existing `config.json` controls the application ID, name, SDK and assets. The signing keystore was intentionally excluded from this ZIP; configure your own private signing credentials outside source control for release builds.

## ERO event-driven notification sync

- Notification capture is provided by Android's `NotificationListenerService`. The device owner must explicitly enable ERO under Android **Notification access** settings. Capture can also be paused in the Device Center settings.
- Notification events are kept in the app's private local preferences (bounded history and bounded upload queue).
- Cloud sync is **off by default**. In Device Center → Access & settings, enter an HTTPS endpoint and explicitly enable event-driven sync.
- When a notification arrives, ERO queues a sync job. WorkManager waits for a connected network and POSTs a JSON payload to the configured endpoint. Failed network/server attempts are retried. A successful 2xx response removes the sent batch from the local queue.
- Payload shape: `{ "source": "ERO-Android", "eventType": "notification_batch", "sentAt": 0, "events": [{ "eventId": "...", "package": "...", "title": "...", "text": "...", "time": 0 }] }`.
- The backend should authenticate the device/request, validate the payload, apply retention limits, and avoid logging notification contents. Use a dedicated HTTPS endpoint; do not use a public unauthenticated collector for private notification content.
- The foreground background-service notification remains visible. Android controls its appearance and may show additional system indicators. Battery optimization, force-stop, manufacturer policies, and OS background limits can delay restart or sync.

The Gradle build could not be executed in this environment because the Gradle distribution host was unreachable. Run the repository's GitHub Actions workflow to perform the full Android build.
