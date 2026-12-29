package com.example.soskhancap.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.soskhancap.model.ContactItem;
import com.example.soskhancap.model.SosHistoryItem;

import java.util.ArrayList;

public class SosDbHelper extends SQLiteOpenHelper {

    public static final int MAX_CONTACTS = 2;

    private static final String DB_NAME = "soskhancap.db";
    private static final int DB_VERSION = 2;

    private static final String TABLE_CONTACTS = "contacts";
    private static final String COL_ID = "id";
    private static final String COL_NAME = "name";
    private static final String COL_PHONE = "phone";
    private static final String COL_IS_PRIMARY = "is_primary";

    private static final String TABLE_HISTORY = "sos_history";
    private static final String COL_TIMESTAMP_MS = "timestamp_ms";
    private static final String COL_CREATED_AT = "created_at";
    private static final String COL_LAT = "latitude";
    private static final String COL_LNG = "longitude";
    private static final String COL_MAPS_LINK = "maps_link";
    private static final String COL_RESULT_STATUS = "result_status";
    private static final String COL_TRIGGER_SOURCE = "trigger_source";
    private static final String COL_SYNCED = "synced";

    public SosDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createContactsSql = "CREATE TABLE IF NOT EXISTS " + TABLE_CONTACTS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_NAME + " TEXT NOT NULL, "
                + COL_PHONE + " TEXT NOT NULL, "
                + COL_IS_PRIMARY + " INTEGER NOT NULL DEFAULT 0"
                + ")";
        db.execSQL(createContactsSql);
        createHistoryTable(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Dùng CREATE TABLE IF NOT EXISTS để nâng cấp DB từ v1 lên v2 mà không làm mất danh bạ đã lưu
        if (oldVersion < 2) {
            createHistoryTable(db);
        }
    }

    private void createHistoryTable(SQLiteDatabase db) {
        String sql = "CREATE TABLE IF NOT EXISTS " + TABLE_HISTORY + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TIMESTAMP_MS + " INTEGER NOT NULL, "
                + COL_CREATED_AT + " TEXT NOT NULL, "
                + COL_LAT + " REAL NOT NULL DEFAULT 0, "
                + COL_LNG + " REAL NOT NULL DEFAULT 0, "
                + COL_MAPS_LINK + " TEXT NOT NULL DEFAULT '', "
                + COL_RESULT_STATUS + " TEXT NOT NULL, "
                + COL_TRIGGER_SOURCE + " TEXT NOT NULL DEFAULT 'Thủ công', "
                + COL_SYNCED + " INTEGER NOT NULL DEFAULT 0"
                + ")";
        db.execSQL(sql);
    }

    public ArrayList<ContactItem> getAllContacts() {
        ArrayList<ContactItem> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                TABLE_CONTACTS,
                null,
                null,
                null,
                null,
                null,
                COL_IS_PRIMARY + " DESC, " + COL_ID + " ASC"
        )) {
            while (c.moveToNext()) {
                int id = c.getInt(c.getColumnIndexOrThrow(COL_ID));
                String name = c.getString(c.getColumnIndexOrThrow(COL_NAME));
                String phone = c.getString(c.getColumnIndexOrThrow(COL_PHONE));
                boolean isPrimary = c.getInt(c.getColumnIndexOrThrow(COL_IS_PRIMARY)) == 1;
                list.add(new ContactItem(id, name, phone, isPrimary));
            }
        }
        return list;
    }

    public int getContactCount() {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + TABLE_CONTACTS, null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public boolean existsByPhone(String rawPhone) {
        String normalized = normalizePhone(rawPhone);
        if (normalized.isEmpty()) {
            return false;
        }
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                TABLE_CONTACTS,
                new String[]{COL_ID},
                COL_PHONE + " = ?",
                new String[]{normalized},
                null,
                null,
                null
        )) {
            return c.moveToFirst();
        }
    }

    public long addContact(String name, String rawPhone) {
        String cleanPhone = normalizePhone(rawPhone);
        if (cleanPhone.isEmpty()) {
            return -3;
        }
        int currentCount = getContactCount();
        if (currentCount >= MAX_CONTACTS) {
            return -1;
        }
        if (existsByPhone(cleanPhone)) {
            return -2;
        }

        String safeName = (name == null || name.trim().isEmpty()) ? cleanPhone : name.trim();
        ContentValues values = new ContentValues();
        values.put(COL_NAME, safeName);
        values.put(COL_PHONE, cleanPhone);
        values.put(COL_IS_PRIMARY, currentCount == 0 ? 1 : 0);

        return getWritableDatabase().insert(TABLE_CONTACTS, null, values);
    }

    public void setPrimaryContact(int contactId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues reset = new ContentValues();
            reset.put(COL_IS_PRIMARY, 0);
            db.update(TABLE_CONTACTS, reset, null, null);

            ContentValues promote = new ContentValues();
            promote.put(COL_IS_PRIMARY, 1);
            db.update(TABLE_CONTACTS, promote, COL_ID + " = ?", new String[]{String.valueOf(contactId)});

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void deleteContact(int contactId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_CONTACTS, COL_ID + " = ?", new String[]{String.valueOf(contactId)});

            ArrayList<ContactItem> remaining = getAllContacts();
            boolean hasPrimary = false;
            for (ContactItem item : remaining) {
                if (item.isPrimary()) {
                    hasPrimary = true;
                    break;
                }
            }
            if (!hasPrimary && !remaining.isEmpty()) {
                ContentValues promote = new ContentValues();
                promote.put(COL_IS_PRIMARY, 1);
                db.update(
                        TABLE_CONTACTS,
                        promote,
                        COL_ID + " = ?",
                        new String[]{String.valueOf(remaining.get(0).getId())}
                );
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public long insertHistory(SosHistoryItem item) {
        ContentValues values = new ContentValues();
        values.put(COL_TIMESTAMP_MS, item.getTimestampMs());
        values.put(COL_CREATED_AT, item.getCreatedAt());
        values.put(COL_LAT, item.getLatitude());
        values.put(COL_LNG, item.getLongitude());
        values.put(COL_MAPS_LINK, item.getMapsLink());
        values.put(COL_RESULT_STATUS, item.getResultStatus());
        values.put(COL_TRIGGER_SOURCE, item.getTriggerSource());
        values.put(COL_SYNCED, item.isSynced() ? 1 : 0);
        return getWritableDatabase().insert(TABLE_HISTORY, null, values);
    }

    public ArrayList<SosHistoryItem> getAllHistory() {
        return queryHistory(null, null);
    }

    public ArrayList<SosHistoryItem> getUnsyncedHistory() {
        return queryHistory(COL_SYNCED + " = ?", new String[]{"0"});
    }

    private ArrayList<SosHistoryItem> queryHistory(String selection, String[] selectionArgs) {
        ArrayList<SosHistoryItem> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                TABLE_HISTORY,
                null,
                selection,
                selectionArgs,
                null,
                null,
                COL_TIMESTAMP_MS + " DESC, " + COL_ID + " DESC"
        )) {
            while (c.moveToNext()) {
                list.add(new SosHistoryItem(
                        c.getInt(c.getColumnIndexOrThrow(COL_ID)),
                        c.getLong(c.getColumnIndexOrThrow(COL_TIMESTAMP_MS)),
                        c.getString(c.getColumnIndexOrThrow(COL_CREATED_AT)),
                        c.getDouble(c.getColumnIndexOrThrow(COL_LAT)),
                        c.getDouble(c.getColumnIndexOrThrow(COL_LNG)),
                        c.getString(c.getColumnIndexOrThrow(COL_MAPS_LINK)),
                        c.getString(c.getColumnIndexOrThrow(COL_RESULT_STATUS)),
                        c.getString(c.getColumnIndexOrThrow(COL_TRIGGER_SOURCE)),
                        c.getInt(c.getColumnIndexOrThrow(COL_SYNCED)) == 1
                ));
            }
        }
        return list;
    }

    public boolean existsHistoryByTimestamp(long timestampMs) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(
                TABLE_HISTORY,
                new String[]{COL_ID},
                COL_TIMESTAMP_MS + " = ?",
                new String[]{String.valueOf(timestampMs)},
                null,
                null,
                null
        )) {
            return c.moveToFirst();
        }
    }

    public void markHistorySynced(int historyId) {
        ContentValues values = new ContentValues();
        values.put(COL_SYNCED, 1);
        getWritableDatabase().update(
                TABLE_HISTORY,
                values,
                COL_ID + " = ?",
                new String[]{String.valueOf(historyId)}
        );
    }

    public void deleteHistory(int historyId) {
        getWritableDatabase().delete(
                TABLE_HISTORY,
                COL_ID + " = ?",
                new String[]{String.valueOf(historyId)}
        );
    }

    public static String normalizePhone(String rawPhone) {
        if (rawPhone == null) {
            return "";
        }
        String trimmed = rawPhone.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < trimmed.length(); i++) {
            char ch = trimmed.charAt(i);
            if (ch == '+' && sb.length() == 0) {
                sb.append(ch);
            } else if (Character.isDigit(ch)) {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
