package de.danoeh.antennapod.ui.episodeslist;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.playback.service.PlaybackStatus;
import de.danoeh.antennapod.storage.database.DBWriter;
import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.List;

public final class SaveActions {
    private static final long UNDO_WINDOW_MILLIS = 6000;

    private SaveActions() {
    }

    public static void save(Context context, List<FeedItem> items) {
        List<FeedItem> toSave = new ArrayList<>();
        List<FeedItem> wereNew = new ArrayList<>();
        for (FeedItem item : items) {
            if (!item.isTagged(FeedItem.TAG_SAVED)) {
                toSave.add(item);
            }
            if (item.isNew()) {
                wereNew.add(item);
            }
        }
        DBWriter.addSavedItems(toSave);
        if (!wereNew.isEmpty()) {
            DBWriter.markItemsPlayed(FeedItem.UNPLAYED, false, wereNew);
        }
        EventBus.getDefault().post(new MessageEvent(context.getResources()
                .getQuantityString(R.plurals.added_to_saved_message, toSave.size(), toSave.size())));
    }

    public static void removeWithUndo(Context context, List<FeedItem> items) {
        List<FeedItem> toRemove = new ArrayList<>();
        List<FeedMedia> toDelete = new ArrayList<>();
        for (FeedItem item : items) {
            if (!item.isTagged(FeedItem.TAG_SAVED)) {
                continue;
            }
            toRemove.add(item);
            FeedMedia media = item.getMedia();
            if (media != null && item.getFeed() != null && !item.getFeed().isLocalFeed()
                    && !PlaybackStatus.isCurrentlyPlaying(media)
                    && (media.isDownloaded()
                        || DownloadServiceInterface.get().isDownloadingEpisode(media.getDownloadUrl()))) {
                toDelete.add(media);
            }
        }
        if (toRemove.isEmpty()) {
            return;
        }
        final Runnable undoRemoval = DBWriter.removeSavedItemsWithUndo(toRemove);
        final Context appContext = context.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());
        final Runnable deleteDownloads = () -> {
            for (FeedMedia media : toDelete) {
                if (DownloadServiceInterface.get().isDownloadingEpisode(media.getDownloadUrl())) {
                    DownloadServiceInterface.get().cancel(appContext, media);
                } else if (!PlaybackStatus.isCurrentlyPlaying(media)) {
                    DBWriter.deleteFeedMediaOfItem(appContext, media);
                }
            }
        };
        if (!toDelete.isEmpty()) {
            handler.postDelayed(deleteDownloads, UNDO_WINDOW_MILLIS);
        }
        String message = toDelete.isEmpty()
                ? context.getResources().getQuantityString(R.plurals.removed_from_saved_message,
                        toRemove.size(), toRemove.size())
                : context.getResources().getQuantityString(R.plurals.removed_from_saved_and_deleted_message,
                        toRemove.size(), toRemove.size());
        EventBus.getDefault().post(new MessageEvent(message, ctx -> {
            handler.removeCallbacks(deleteDownloads);
            undoRemoval.run();
        }, context.getString(R.string.undo)));
    }
}
