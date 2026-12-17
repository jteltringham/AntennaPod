package de.danoeh.antennapod.ui.swipeactions;

import android.content.Context;
import androidx.fragment.app.Fragment;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.ui.episodeslist.SaveActions;

import java.util.Collections;

public class SaveSwipeAction implements SwipeAction {

    @Override
    public String getId() {
        return SAVE;
    }

    @Override
    public int getActionIcon() {
        return R.drawable.ic_bookmark;
    }

    @Override
    public int getActionColor() {
        return R.attr.icon_purple;
    }

    @Override
    public String getTitle(Context context) {
        return context.getString(R.string.save_or_remove_label);
    }

    @Override
    public void performAction(FeedItem item, Fragment fragment, FeedItemFilter filter) {
        if (item.isTagged(FeedItem.TAG_SAVED)) {
            SaveActions.removeWithUndo(fragment.requireContext(), Collections.singletonList(item));
        } else {
            SaveActions.save(fragment.requireContext(), Collections.singletonList(item));
        }
    }

    @Override
    public boolean willRemove(FeedItemFilter filter, FeedItem item) {
        if (item.isTagged(FeedItem.TAG_SAVED)) {
            return filter.showIsSaved;
        }
        return filter.showNew || filter.showNotSaved;
    }
}
