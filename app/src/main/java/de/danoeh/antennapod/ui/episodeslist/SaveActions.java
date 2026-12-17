package de.danoeh.antennapod.ui.episodeslist;

import android.content.Context;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.storage.database.DBWriter;
import org.greenrobot.eventbus.EventBus;

import java.util.ArrayList;
import java.util.List;

public final class SaveActions {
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
        for (FeedItem item : items) {
            if (item.isTagged(FeedItem.TAG_SAVED)) {
                toRemove.add(item);
            }
        }
        if (toRemove.isEmpty()) {
            return;
        }
        Runnable undo = DBWriter.removeSavedItemsWithUndo(toRemove);
        EventBus.getDefault().post(new MessageEvent(context.getResources()
                .getQuantityString(R.plurals.removed_from_saved_message, toRemove.size(), toRemove.size()),
                ctx -> undo.run(), context.getString(R.string.undo)));
    }
}
