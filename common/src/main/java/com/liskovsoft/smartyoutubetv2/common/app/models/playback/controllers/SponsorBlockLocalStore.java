package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.liskovsoft.mediaserviceinterfaces.data.SponsorSegment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * On-device SponsorBlock segment store.
 *
 * Community imports and personal segments are kept in separate rows. Playback
 * reads only this database; it does not contact SponsorBlock.
 */
public final class SponsorBlockLocalStore {
    private static final int DB_VERSION = 1;
    private static final String DB_NAME = "sponsorblock-local.db";
    private static final String TABLE_SEGMENTS = "segments";
    private static final String COL_ID = "_id";
    private static final String COL_VIDEO_ID = "video_id";
    private static final String COL_START_MS = "start_ms";
    private static final String COL_END_MS = "end_ms";
    private static final String COL_CATEGORY = "category";
    private static final String COL_ACTION = "action";
    private static final String COL_SOURCE = "source";
    private static final int SOURCE_COMMUNITY = 0;
    private static final int SOURCE_PERSONAL = 1;

    private static SponsorBlockLocalStore sInstance;
    private final DatabaseHelper mHelper;

    private SponsorBlockLocalStore(Context context) {
        mHelper = new DatabaseHelper(context.getApplicationContext());
    }

    public static synchronized SponsorBlockLocalStore instance(Context context) {
        if (sInstance == null) {
            sInstance = new SponsorBlockLocalStore(context);
        }
        return sInstance;
    }

    /** Returns all locally available segments for a video, ordered by start time. */
    public synchronized List<SponsorSegment> getSegments(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return Collections.emptyList();
        }

        List<SponsorSegment> result = new ArrayList<>();
        SQLiteDatabase db = mHelper.getReadableDatabase();
        try (Cursor cursor = db.query(TABLE_SEGMENTS,
                new String[]{COL_START_MS, COL_END_MS, COL_CATEGORY, COL_ACTION},
                COL_VIDEO_ID + "=?",
                new String[]{videoId},
                null, null, COL_START_MS + " ASC, " + COL_END_MS + " ASC")) {
            while (cursor.moveToNext()) {
                long startMs = cursor.getLong(0);
                long endMs = cursor.getLong(1);
                String category = cursor.getString(2);
                String action = cursor.getString(3);
                if (isValid(startMs, endMs, category)) {
                    result.add(new LocalSegment(startMs, endMs, category, action));
                }
            }
        }
        return result;
    }

    /**
     * Replaces imported community rows for one video without touching personal rows.
     * This is intentionally local-only: callers must supply data already imported
     * onto the device; this class performs no network requests.
     */
    public synchronized void saveCommunitySegments(String videoId, List<SponsorSegment> segments) {
        if (videoId == null || videoId.isEmpty() || segments == null) {
            return;
        }

        SQLiteDatabase db = mHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_SEGMENTS,
                    COL_VIDEO_ID + "=? AND " + COL_SOURCE + "=?",
                    new String[]{videoId, String.valueOf(SOURCE_COMMUNITY)});
            for (SponsorSegment segment : segments) {
                if (segment != null && isValid(segment.getStartMs(), segment.getEndMs(), segment.getCategory())) {
                    db.insertOrThrow(TABLE_SEGMENTS, null,
                            toValues(videoId, segment.getStartMs(), segment.getEndMs(),
                                    segment.getCategory(), segment.getAction(), SOURCE_COMMUNITY));
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Saves a user-created segment. Times are milliseconds. */
    public synchronized boolean addPersonalSegment(String videoId, long startMs, long endMs,
                                                    String category, String action) {
        if (videoId == null || videoId.isEmpty() || !isValid(startMs, endMs, category)) {
            return false;
        }

        SQLiteDatabase db = mHelper.getWritableDatabase();
        return db.insert(TABLE_SEGMENTS, null,
                toValues(videoId, startMs, endMs, category,
                        action == null ? SponsorSegment.ACTION_SKIP : action,
                        SOURCE_PERSONAL)) != -1;
    }

    public synchronized int removePersonalSegments(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return 0;
        }
        return mHelper.getWritableDatabase().delete(TABLE_SEGMENTS,
                COL_VIDEO_ID + "=? AND " + COL_SOURCE + "=?",
                new String[]{videoId, String.valueOf(SOURCE_PERSONAL)});
    }

    public synchronized int getPersonalSegmentCount(String videoId) {
        if (videoId == null || videoId.isEmpty()) {
            return 0;
        }

        int count = 0;
        try (Cursor cursor = mHelper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_SEGMENTS + " WHERE " + COL_VIDEO_ID
                        + "=? AND " + COL_SOURCE + "=?",
                new String[]{videoId, String.valueOf(SOURCE_PERSONAL)})) {
            if (cursor.moveToFirst()) {
                count = cursor.getInt(0);
            }
        }
        return count;
    }

    private static ContentValues toValues(String videoId, long startMs, long endMs,
                                          String category, String action, int source) {
        ContentValues values = new ContentValues();
        values.put(COL_VIDEO_ID, videoId);
        values.put(COL_START_MS, startMs);
        values.put(COL_END_MS, endMs);
        values.put(COL_CATEGORY, category);
        values.put(COL_ACTION, action == null ? SponsorSegment.ACTION_SKIP : action);
        values.put(COL_SOURCE, source);
        return values;
    }

    private static boolean isValid(long startMs, long endMs, String category) {
        return startMs >= 0 && endMs > startMs && category != null && !category.trim().isEmpty();
    }

    private static final class LocalSegment implements SponsorSegment {
        private final long mStartMs;
        private final long mEndMs;
        private final String mCategory;
        private final String mAction;

        private LocalSegment(long startMs, long endMs, String category, String action) {
            mStartMs = startMs;
            mEndMs = endMs;
            mCategory = category;
            mAction = action == null ? SponsorSegment.ACTION_SKIP : action;
        }

        @Override
        public long getStartMs() {
            return mStartMs;
        }

        @Override
        public long getEndMs() {
            return mEndMs;
        }

        @Override
        public String getCategory() {
            return mCategory;
        }

        @Override
        public String getAction() {
            return mAction;
        }
    }

    private static final class DatabaseHelper extends SQLiteOpenHelper {
        private DatabaseHelper(Context context) {
            super(context, DB_NAME, null, DB_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE " + TABLE_SEGMENTS + " ("
                    + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + COL_VIDEO_ID + " TEXT NOT NULL, "
                    + COL_START_MS + " INTEGER NOT NULL, "
                    + COL_END_MS + " INTEGER NOT NULL, "
                    + COL_CATEGORY + " TEXT NOT NULL, "
                    + COL_ACTION + " TEXT NOT NULL, "
                    + COL_SOURCE + " INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX idx_sponsor_segments_video "
                    + "ON " + TABLE_SEGMENTS + "(" + COL_VIDEO_ID + ", " + COL_START_MS + ")");
            db.execSQL("CREATE INDEX idx_sponsor_segments_source "
                    + "ON " + TABLE_SEGMENTS + "(" + COL_VIDEO_ID + ", " + COL_SOURCE + ")");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            // Version 1 is the first SQLite schema; future upgrades must preserve user rows.
        }
    }
}
