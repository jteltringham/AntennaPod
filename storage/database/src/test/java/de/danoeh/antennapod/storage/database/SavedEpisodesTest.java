package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueue;
import de.danoeh.antennapod.net.sync.serviceinterface.SynchronizationQueueStub;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class SavedEpisodesTest {
    private static final long DAY = 24L * 3600L * 1000L;
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.close();
        SynchronizationQueue.setInstance(new SynchronizationQueueStub());
    }

    @After
    public void tearDown() {
        DBWriter.tearDownTests();
        PodDBAdapter.deleteDatabase();
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void testSaveAndUnsave() throws Exception {
        Feed feed = storeFeed("feed", 3);
        FeedItem item = feed.getItems().get(1);
        DBWriter.addSavedItems(Collections.singletonList(item)).get();
        assertEquals(Collections.singleton(item.getId()), savedIds());
        assertTrue(DBReader.getFeedItem(item.getId()).isTagged(FeedItem.TAG_SAVED));

        DBWriter.removeSavedItems(Collections.singletonList(item)).get();
        assertTrue(savedIds().isEmpty());
        assertFalse(DBReader.getFeedItem(item.getId()).isTagged(FeedItem.TAG_SAVED));
    }

    @Test
    public void testSavingTwiceKeepsOriginalSaveTime() throws Exception {
        Feed feed = storeFeed("feed", 1);
        FeedItem item = feed.getItems().get(0);
        DBWriter.addSavedItems(Collections.singletonList(item)).get();
        long firstSavedAt = savedAt().get(item.getId());
        Thread.sleep(5);
        DBWriter.addSavedItems(Collections.singletonList(item)).get();
        assertEquals(firstSavedAt, (long) savedAt().get(item.getId()));
        assertEquals(1, savedIds().size());
    }

    @Test
    public void testFeedRefreshDoesNotOverwriteSaved() throws Exception {
        Feed feed = storeFeed("feed", 3);
        FeedItem item = feed.getItems().get(0);
        DBWriter.addSavedItems(Collections.singletonList(item)).get();

        Feed refreshed = createFeed("feed");
        for (int i = 0; i < 4; i++) {
            refreshed.getItems().add(createItem("item-" + i, "Changed title " + i, refreshed, new Date(i * DAY)));
        }
        FeedDatabaseWriter.updateFeed(context, refreshed, false);
        DBWriter.tearDownTests();

        assertEquals(Collections.singleton(item.getId()), savedIds());
        String expectedTitle = "Changed title " + item.getItemIdentifier().substring("item-".length());
        assertEquals(expectedTitle, DBReader.getFeedItem(item.getId()).getTitle());
    }

    @Test
    public void testStaleItemWritesDoNotClearSaved() throws Exception {
        Feed feed = storeFeed("feed", 2);
        FeedItem stale = DBReader.getFeedItem(feed.getItems().get(0).getId());
        assertFalse(stale.isTagged(FeedItem.TAG_SAVED));

        FeedItem fresh = DBReader.getFeedItem(stale.getId());
        DBWriter.addSavedItems(Collections.singletonList(fresh)).get();

        stale.setTitle("Edited from a stale copy");
        DBWriter.setFeedItem(stale, false).get();
        DBWriter.setItemList(Collections.singletonList(stale)).get();
        DBWriter.markItemsPlayed(FeedItem.PLAYED, true, Collections.singletonList(stale)).get();
        DBWriter.setCompleteFeed(DBReader.getFeed(feed.getId(), true, 0, Integer.MAX_VALUE)).get();

        assertEquals(Collections.singleton(stale.getId()), savedIds());
        FeedItem reloaded = DBReader.getFeedItem(stale.getId());
        assertTrue(reloaded.isTagged(FeedItem.TAG_SAVED));
        assertTrue(reloaded.isPlayed());
    }

    @Test
    public void testDeletingAudioKeepsSaved() throws Exception {
        Feed feed = storeFeed("feed", 1);
        FeedItem item = DBReader.getFeedItem(feed.getItems().get(0).getId());
        File audio = File.createTempFile("episode", ".mp3");
        item.getMedia().setLocalFileUrl(audio.getAbsolutePath());
        item.getMedia().setDownloaded(true, System.currentTimeMillis());
        DBWriter.setMediaDownloadInformation(item.getMedia()).get();
        DBWriter.addSavedItems(Collections.singletonList(item)).get();

        DBWriter.deleteFeedMediaOfItem(context, item.getMedia()).get();

        FeedItem reloaded = DBReader.getFeedItem(item.getId());
        assertFalse(reloaded.isDownloaded());
        assertFalse(audio.exists());
        assertTrue(reloaded.isTagged(FeedItem.TAG_SAVED));
    }

    @Test
    public void testSavedFilter() throws Exception {
        Feed feed = storeFeed("feed", 3);
        DBWriter.addSavedItems(Collections.singletonList(feed.getItems().get(2))).get();
        List<FeedItem> saved = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.IS_SAVED), SortOrder.DATE_NEW_OLD);
        assertEquals(1, saved.size());
        assertEquals(feed.getItems().get(2).getId(), saved.get(0).getId());
        List<FeedItem> notSaved = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.NOT_SAVED), SortOrder.DATE_NEW_OLD);
        assertEquals(2, notSaved.size());
    }

    @Test
    public void testDeletingFeedRemovesSavedRows() throws Exception {
        Feed feed = storeFeed("feed", 2);
        DBWriter.addSavedItems(feed.getItems()).get();
        DBWriter.deleteFeed(context, feed.getId()).get();
        assertTrue(savedIds().isEmpty());
    }

    @Test
    public void testNewEpisodesActionAddToSaved() throws Exception {
        Feed feed = storeFeed("feed", 2);
        FeedPreferences preferences = feed.getPreferences();
        preferences.setAutoDownload(FeedPreferences.AutoDownloadSetting.DISABLED);
        preferences.setNewEpisodesAction(FeedPreferences.NewEpisodesAction.ADD_TO_SAVED);
        DBWriter.setFeedPreferences(preferences).get();

        Feed refreshed = createFeed("feed");
        for (int i = 0; i < 3; i++) {
            refreshed.getItems().add(createItem("item-" + i, "Item " + i, refreshed, new Date(i * DAY)));
        }
        FeedDatabaseWriter.updateFeed(context, refreshed, false);
        DBWriter.tearDownTests();

        FeedItem newItem = DBReader.getFeedItemByGuidOrEpisodeUrl("item-2", "url-Item 2");
        assertEquals(Collections.singleton(newItem.getId()), savedIds());
        assertFalse(newItem.isNew());
        assertFalse(newItem.isDownloaded());
    }

    @Test
    public void testUpstreamDatabaseIsConvertedOnFirstOpen() throws Exception {
        Feed feed = storeFeed("feed", 4);
        long downloadDate = 1700000000000L;
        FeedItem downloadedMissingFile = DBReader.getFeedItem(feed.getItems().get(0).getId());
        markDownloaded(downloadedMissingFile, downloadDate, "/nonexistent/episode-0.mp3");
        FeedItem legacyDownload = DBReader.getFeedItem(feed.getItems().get(1).getId());
        markDownloaded(legacyDownload, 1, "/nonexistent/episode-1.mp3");
        final long notDownloadedId = feed.getItems().get(2).getId();

        Feed localFeed = storeFeed(Feed.PREFIX_LOCAL_FOLDER + "content://folder", 1);
        FeedItem localItem = DBReader.getFeedItem(localFeed.getItems().get(0).getId());
        markDownloaded(localItem, downloadDate, "content://folder/episode.mp3");

        simulateUpstreamDatabase();

        Set<Long> expected = new HashSet<>();
        expected.add(downloadedMissingFile.getId());
        expected.add(legacyDownload.getId());
        assertEquals(expected, savedIds());
        assertFalse(savedIds().contains(notDownloadedId));
        Map<Long, Long> savedAt = savedAt();
        assertEquals(downloadDate, (long) savedAt.get(downloadedMissingFile.getId()));
        assertEquals(legacyDownload.getPubDate().getTime(), (long) savedAt.get(legacyDownload.getId()));
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        assertEquals(2, adapter.getSavedImportSnapshotCount());
        adapter.close();

        DBWriter.removeSavedItems(Collections.singletonList(legacyDownload)).get();
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
        assertEquals(Collections.singleton(downloadedMissingFile.getId()), savedIds());
    }

    @Test
    public void testForkDatabaseIsNotConvertedAgain() throws Exception {
        Feed feed = storeFeed("feed", 1);
        FeedItem item = DBReader.getFeedItem(feed.getItems().get(0).getId());
        markDownloaded(item, 1700000000000L, "/nonexistent/episode.mp3");
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
        assertTrue(savedIds().isEmpty());
    }

    @Test
    public void testUndoRemovalRestoresSaveTime() throws Exception {
        Feed feed = storeFeed("feed", 1);
        FeedItem item = feed.getItems().get(0);
        DBWriter.addSavedItems(Collections.singletonList(item)).get();
        long savedAt = savedAt().get(item.getId());

        Runnable undo = DBWriter.removeSavedItemsWithUndo(Collections.singletonList(item));
        DBWriter.tearDownTests();
        assertTrue(savedIds().isEmpty());
        undo.run();
        DBWriter.tearDownTests();
        assertEquals(savedAt, (long) savedAt().get(item.getId()));
        assertTrue(item.isTagged(FeedItem.TAG_SAVED));
    }

    @Test
    public void testSortBySaveDate() throws Exception {
        Feed feed = storeFeed("feed", 3);
        List<FeedItem> items = feed.getItems();
        for (FeedItem item : new FeedItem[]{items.get(1), items.get(2), items.get(0)}) {
            DBWriter.addSavedItems(Collections.singletonList(item)).get();
            Thread.sleep(5);
        }
        List<FeedItem> newestFirst = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.IS_SAVED), SortOrder.SAVED_NEW_OLD);
        assertEquals(items.get(0).getId(), newestFirst.get(0).getId());
        assertEquals(items.get(2).getId(), newestFirst.get(1).getId());
        assertEquals(items.get(1).getId(), newestFirst.get(2).getId());
        List<FeedItem> oldestFirst = DBReader.getEpisodes(0, Integer.MAX_VALUE,
                new FeedItemFilter(FeedItemFilter.IS_SAVED), SortOrder.SAVED_OLD_NEW);
        assertEquals(items.get(1).getId(), oldestFirst.get(0).getId());
    }

    @Test
    public void testAgeLimitAndMarkingOlderAsReviewed() throws Exception {
        Feed feed = storeFeed("feed", 3);
        DBWriter.markItemsPlayed(FeedItem.NEW, false, feed.getItems()).get();
        FeedItemFilter recentNew = new FeedItemFilter(FeedItemFilter.NEW).withPublishedAfter(DAY);
        assertEquals(2, DBReader.getTotalEpisodeCount(recentNew));
        assertEquals(3, DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.NEW)));

        DBWriter.removeNewFlagsPublishedBefore(DAY).get();
        assertEquals(2, DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.NEW)));
        assertEquals(3, DBReader.getTotalEpisodeCount(FeedItemFilter.unfiltered()));
    }

    private void simulateUpstreamDatabase() {
        DBWriter.tearDownTests();
        PodDBAdapter.tearDownTests();
        File path = context.getDatabasePath(PodDBAdapter.DATABASE_NAME);
        SQLiteDatabase raw = SQLiteDatabase.openDatabase(path.getAbsolutePath(), null,
                SQLiteDatabase.OPEN_READWRITE);
        raw.execSQL("DROP TABLE " + PodDBAdapter.TABLE_NAME_SAVED);
        raw.execSQL("DROP TABLE " + PodDBAdapter.TABLE_NAME_SAVED_IMPORT_SNAPSHOT);
        raw.close();
    }

    private void markDownloaded(FeedItem item, long downloadDate, String fileUrl) throws Exception {
        item.getMedia().setLocalFileUrl(fileUrl);
        item.getMedia().setDownloaded(true, downloadDate);
        DBWriter.setMediaDownloadInformation(item.getMedia()).get();
    }

    private Set<Long> savedIds() {
        return new HashSet<>(savedAt().keySet());
    }

    private Map<Long, Long> savedAt() {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        Map<Long, Long> result = adapter.getSavedAtByItemId();
        adapter.close();
        return result;
    }

    private Feed storeFeed(String url, int numItems) {
        Feed feed = createFeed(url);
        for (int i = 0; i < numItems; i++) {
            feed.getItems().add(createItem("item-" + i, "Item " + i, feed, new Date(i * DAY)));
        }
        feed.setState(Feed.STATE_SUBSCRIBED);
        Feed stored = FeedDatabaseWriter.updateFeed(context, feed, false);
        DBWriter.tearDownTests();
        return DBReader.getFeed(stored.getId(), true, 0, Integer.MAX_VALUE);
    }

    private Feed createFeed(String url) {
        Feed feed = new Feed(url, null, null);
        feed.setItems(new ArrayList<>());
        return feed;
    }

    private FeedItem createItem(String identifier, String title, Feed feed, Date pubDate) {
        FeedItem item = new FeedItem();
        item.setItemIdentifier(identifier);
        item.setTitle(title);
        item.setPubDate(pubDate);
        item.setMedia(new FeedMedia(item, "url-" + title, 2, "mime"));
        item.setFeed(feed);
        return item;
    }
}
