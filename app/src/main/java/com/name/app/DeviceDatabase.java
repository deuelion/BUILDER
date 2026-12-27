package com.example.webviewapp;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Private, app-scoped SQLite store. The database is not shared with other apps. */
public class DeviceDatabase extends SQLiteOpenHelper {
    public DeviceDatabase(Context context) { super(context, "index.db", null, 1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE app_data (name TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL, updated_at INTEGER NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) { }
    public synchronized boolean put(String name, String value) {
        if (name == null || name.trim().isEmpty() || value == null) return false;
        ContentValues v = new ContentValues(); v.put("name", name); v.put("value", value); v.put("updated_at", System.currentTimeMillis());
        return getWritableDatabase().insertWithOnConflict("app_data", null, v, SQLiteDatabase.CONFLICT_REPLACE) != -1;
    }
    public synchronized String get(String name) {
        try (Cursor c = getReadableDatabase().query("app_data", new String[]{"value"}, "name=?", new String[]{name}, null, null, null)) {
            return c.moveToFirst() ? c.getString(0) : null;
        }
    }
    public synchronized boolean delete(String name) { return getWritableDatabase().delete("app_data", "name=?", new String[]{name}) > 0; }
    public synchronized int count() { try (Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM app_data", null)) { return c.moveToFirst()?c.getInt(0):0; } }
}
