/* ERO Android bridge. Available only inside the native Android WebView. */
(function (global) {
  'use strict';
  if (!global.EROAndroid) return;

  global.ANDROID = Object.freeze({
    isAvailable: true,
    version: () => global.EROAndroid.version(),
    dbPut: (name,value) => global.EROAndroid.dbPut(name,value),
    dbGet: name => global.EROAndroid.dbGet(name),
    dbDelete: name => global.EROAndroid.dbDelete(name),
    getDatabaseInfo: () => JSON.parse(global.EROAndroid.getDatabaseInfo() || '{}'),
    isDeviceAdminActive: () => global.EROAndroid.isDeviceAdminActive(),
    requestDeviceAdmin: () => global.EROAndroid.requestDeviceAdmin(),
    openDeviceAdminSettings: () => global.EROAndroid.openDeviceAdminSettings(),
    startBackground: () => global.EROAndroid.openNotificationAccessSettings(),
    stopBackground: () => true,
    isBackgroundEnabled: () => false,
    enableNotificationAccess: () => global.EROAndroid.openNotificationAccessSettings(),
    getNotifications: () => JSON.parse(global.EROAndroid.readNotifications() || '[]'),
    isNotificationCaptureEnabled: () => global.EROAndroid.isNotificationCaptureEnabled(),
    setNotificationCaptureEnabled: enabled => global.EROAndroid.setNotificationCaptureEnabled(!!enabled),
    getBackendEndpoint: () => global.EROAndroid.getBackendEndpoint(),
    setBackendEndpoint: url => global.EROAndroid.setBackendEndpoint(url),
    setNotificationSyncEnabled: enabled => global.EROAndroid.setNotificationSyncEnabled(!!enabled),
    isNotificationSyncEnabled: () => global.EROAndroid.isNotificationSyncEnabled(),
    getNotificationSyncStatus: () => JSON.parse(global.EROAndroid.getNotificationSyncStatus() || '{}'),
    requestSmsPermission: () => global.EROAndroid.requestSmsPermission(),
    getSms: (limit = 50) => JSON.parse(global.EROAndroid.readSms(limit) || '[]'),
    requestCallLogPermission: () => global.EROAndroid.requestCallLogPermission(),
    getCallLog: (limit = 50) => JSON.parse(global.EROAndroid.readCallLog(limit) || '[]'),
    selectFiles: () => new Promise(resolve => {
      const handler = event => {
        global.removeEventListener('ero-files-selected', handler);
        resolve(event.detail || []);
      };
      global.addEventListener('ero-files-selected', handler, { once: true });
      global.EROAndroid.openFilePicker();
    }),
    readFile: uri => JSON.parse(global.EROAndroid.readSelectedFile(uri) || '{}'),
    selectFolder: () => new Promise(resolve => {
      const handler = event => { global.removeEventListener('ero-folder-selected', handler); resolve(event.detail || null); };
      global.addEventListener('ero-folder-selected', handler, { once: true });
      global.EROAndroid.openFolderPicker();
    }),
    listFolder: uri => JSON.parse(global.EROAndroid.listFolder(uri) || '[]'),
    openAppNotificationSettings: () => global.EROAndroid.openAppNotificationSettings()
  });
})(window);
