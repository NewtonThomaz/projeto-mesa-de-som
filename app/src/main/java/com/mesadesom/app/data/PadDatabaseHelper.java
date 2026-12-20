package com.mesadesom.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.mesadesom.app.model.SoundPad;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class PadDatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "mesa_de_som.db";
    private static final int DATABASE_VERSION = 3;

    private static final String TABLE_PADS = "sound_pads";
    private static final String COL_ID = "id";
    private static final String COL_TITLE = "title";
    private static final String COL_FILE_PATH = "file_path";
    private static final String COL_ORIGINAL_FILE_NAME = "original_file_name";
    private static final String COL_DURATION_MS = "duration_ms";
    private static final String COL_COLOR_HEX = "color_hex";
    private static final String COL_VOLUME = "volume";
    private static final String COL_LOOP = "loop_enabled";
    private static final String COL_SORT_ORDER = "sort_order";
    private static final String COL_CREATED_AT = "created_at";
    private static final String COL_TRIM_START_MS = "trim_start_ms";
    private static final String COL_TRIM_END_MS = "trim_end_ms";
    private static final String COL_CATEGORY = "category";

    public PadDatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE " + TABLE_PADS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_TITLE + " TEXT NOT NULL, "
                + COL_FILE_PATH + " TEXT NOT NULL, "
                + COL_ORIGINAL_FILE_NAME + " TEXT, "
                + COL_DURATION_MS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_COLOR_HEX + " INTEGER NOT NULL, "
                + COL_VOLUME + " REAL NOT NULL DEFAULT 1.0, "
                + COL_LOOP + " INTEGER NOT NULL DEFAULT 0, "
                + COL_SORT_ORDER + " INTEGER NOT NULL DEFAULT 0, "
                + COL_CREATED_AT + " INTEGER NOT NULL DEFAULT 0, "
                + COL_TRIM_START_MS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_TRIM_END_MS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_CATEGORY + " TEXT NOT NULL DEFAULT '" + SoundPad.DEFAULT_CATEGORY + "'"
                + ")";
        db.execSQL(createTable);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_PADS + " ADD COLUMN " + COL_TRIM_START_MS + " INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE " + TABLE_PADS + " ADD COLUMN " + COL_TRIM_END_MS + " INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE " + TABLE_PADS + " ADD COLUMN " + COL_CATEGORY + " TEXT NOT NULL DEFAULT '" + SoundPad.DEFAULT_CATEGORY + "'");
        }
    }

    public List<SoundPad> getAllPads() {
        List<SoundPad> pads = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String orderBy = COL_SORT_ORDER + " ASC, " + COL_CREATED_AT + " ASC, " + COL_ID + " ASC";

        try (Cursor cursor = db.query(TABLE_PADS, null, null, null, null, null, orderBy)) {
            while (cursor.moveToNext()) {
                pads.add(readPadFromCursor(cursor));
            }
        }
        return pads;
    }

    public SoundPad getPadById(long id) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor cursor = db.query(TABLE_PADS, null, COL_ID + " = ?",
                new String[]{String.valueOf(id)}, null, null, null)) {
            if (cursor.moveToFirst()) {
                return readPadFromCursor(cursor);
            }
        }
        return null;
    }

    public long insertPad(SoundPad pad) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = toContentValues(pad);
        return db.insert(TABLE_PADS, null, values);
    }

    public List<Long> insertPads(List<SoundPad> pads) {
        List<Long> insertedIds = new ArrayList<>();
        if (pads == null || pads.isEmpty()) {
            return insertedIds;
        }
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (SoundPad pad : pads) {
                if (pad == null) {
                    continue;
                }
                long id = db.insert(TABLE_PADS, null, toContentValues(pad));
                if (id > 0L) {
                    pad.setId(id);
                    insertedIds.add(id);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return insertedIds;
    }

    public int updatePad(SoundPad pad) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = toContentValues(pad);
        return db.update(TABLE_PADS, values, COL_ID + " = ?", new String[]{String.valueOf(pad.getId())});
    }

    public void deletePad(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_PADS, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public int deletePads(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        SQLiteDatabase db = getWritableDatabase();
        int deletedCount = 0;
        db.beginTransaction();
        try {
            for (Long id : ids) {
                if (id != null) {
                    deletedCount += db.delete(TABLE_PADS, COL_ID + " = ?", new String[]{String.valueOf(id)});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return deletedCount;
    }

    private SoundPad readPadFromCursor(Cursor cursor) {
        int idxId = cursor.getColumnIndexOrThrow(COL_ID);
        int idxTitle = cursor.getColumnIndexOrThrow(COL_TITLE);
        int idxFilePath = cursor.getColumnIndexOrThrow(COL_FILE_PATH);
        int idxOriginalName = cursor.getColumnIndexOrThrow(COL_ORIGINAL_FILE_NAME);
        int idxDuration = cursor.getColumnIndexOrThrow(COL_DURATION_MS);
        int idxColor = cursor.getColumnIndexOrThrow(COL_COLOR_HEX);
        int idxVolume = cursor.getColumnIndexOrThrow(COL_VOLUME);
        int idxLoop = cursor.getColumnIndexOrThrow(COL_LOOP);
        int idxSortOrder = cursor.getColumnIndexOrThrow(COL_SORT_ORDER);
        int idxCreatedAt = cursor.getColumnIndexOrThrow(COL_CREATED_AT);
        int idxTrimStart = cursor.getColumnIndexOrThrow(COL_TRIM_START_MS);
        int idxTrimEnd = cursor.getColumnIndexOrThrow(COL_TRIM_END_MS);
        int idxCategory = cursor.getColumnIndexOrThrow(COL_CATEGORY);

        return new SoundPad(
                cursor.getLong(idxId),
                cursor.getString(idxTitle),
                cursor.getString(idxFilePath),
                cursor.getString(idxOriginalName),
                cursor.getLong(idxDuration),
                cursor.getInt(idxColor),
                cursor.getFloat(idxVolume),
                cursor.getInt(idxLoop) == 1,
                cursor.getInt(idxSortOrder),
                cursor.getLong(idxCreatedAt),
                cursor.getLong(idxTrimStart),
                cursor.getLong(idxTrimEnd),
                cursor.getString(idxCategory)
        );
    }

    private ContentValues toContentValues(SoundPad pad) {
        ContentValues values = new ContentValues();
        values.put(COL_TITLE, pad.getTitle());
        values.put(COL_FILE_PATH, pad.getFilePath());
        values.put(COL_ORIGINAL_FILE_NAME, pad.getOriginalFileName());
        values.put(COL_DURATION_MS, pad.getDurationMs());
        values.put(COL_COLOR_HEX, pad.getColorHex());
        values.put(COL_VOLUME, SoundPad.clampVolume(pad.getVolume()));
        values.put(COL_LOOP, pad.isLoop() ? 1 : 0);
        values.put(COL_SORT_ORDER, pad.getSortOrder());
        values.put(COL_CREATED_AT, pad.getCreatedAt());
        values.put(COL_TRIM_START_MS, Math.max(0L, pad.getTrimStartMs()));
        values.put(COL_TRIM_END_MS, Math.max(0L, pad.getTrimEndMs()));
        values.put(COL_CATEGORY, pad.getCategory());
        return values;
    }
}
