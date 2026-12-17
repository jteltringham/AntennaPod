package de.danoeh.antennapod.storage.database;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;
import de.danoeh.antennapod.model.feed.Feed;

public class SavedImportConverter {
    private static final String TAG = "SavedImportConverter";
    private static final long MIN_PLAUSIBLE_TIMESTAMP = 24L * 3600L * 1000L;

    private SavedImportConverter() {
    }

    public static boolean convertIfNeeded(SQLiteDatabase db) {
        if (hasSavedTable(db)) {
            return false;
        }
        final long now = System.currentTimeMillis();
        final String downloadedEpisodes = " FROM " + PodDBAdapter.TABLE_NAME_FEED_MEDIA
                + " JOIN " + PodDBAdapter.TABLE_NAME_FEED_ITEMS
                + " ON " + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_FEEDITEM
                + " = " + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_ID
                + " WHERE " + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_DOWNLOAD_DATE + " > 0"
                + " AND " + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_FEED
                + " NOT IN (SELECT " + PodDBAdapter.KEY_ID + " FROM " + PodDBAdapter.TABLE_NAME_FEEDS
                + " WHERE " + PodDBAdapter.KEY_DOWNLOAD_URL + " LIKE '" + Feed.PREFIX_LOCAL_FOLDER + "%')";
        final String savedAt = "CASE WHEN " + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_DOWNLOAD_DATE
                + " > " + MIN_PLAUSIBLE_TIMESTAMP
                + " THEN " + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_DOWNLOAD_DATE
                + " ELSE " + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_PUBDATE + " END";
        db.beginTransaction();
        try {
            db.execSQL(PodDBAdapter.CREATE_TABLE_SAVED);
            db.execSQL(PodDBAdapter.CREATE_TABLE_SAVED_IMPORT_SNAPSHOT);
            db.execSQL("INSERT OR IGNORE INTO " + PodDBAdapter.TABLE_NAME_SAVED_IMPORT_SNAPSHOT
                    + " (" + PodDBAdapter.KEY_FEEDITEM + ", " + PodDBAdapter.KEY_FEED + ", "
                    + PodDBAdapter.KEY_FILE_URL + ", " + PodDBAdapter.KEY_DOWNLOAD_DATE + ", "
                    + PodDBAdapter.KEY_SIZE + ", " + PodDBAdapter.KEY_SNAPSHOT_AT + ")"
                    + " SELECT " + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_ID + ", "
                    + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_FEED + ", "
                    + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_FILE_URL + ", "
                    + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_DOWNLOAD_DATE + ", "
                    + PodDBAdapter.TABLE_NAME_FEED_MEDIA + "." + PodDBAdapter.KEY_SIZE + ", "
                    + now + downloadedEpisodes);
            db.execSQL("INSERT OR IGNORE INTO " + PodDBAdapter.TABLE_NAME_SAVED
                    + " (" + PodDBAdapter.KEY_FEEDITEM + ", " + PodDBAdapter.KEY_FEED + ", "
                    + PodDBAdapter.KEY_SAVED_AT + ", " + PodDBAdapter.KEY_SAVED_ORIGIN + ")"
                    + " SELECT " + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_ID + ", "
                    + PodDBAdapter.TABLE_NAME_FEED_ITEMS + "." + PodDBAdapter.KEY_FEED + ", "
                    + savedAt + ", " + PodDBAdapter.SAVED_ORIGIN_IMPORTED_DOWNLOAD
                    + downloadedEpisodes);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        Log.i(TAG, "Converted downloaded episodes of an upstream database into Saved");
        return true;
    }

    private static boolean hasSavedTable(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                new String[]{PodDBAdapter.TABLE_NAME_SAVED})) {
            return cursor.getCount() > 0;
        }
    }
}
