package de.danoeh.antennapod.ui.screen.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Pair;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.FeedListUpdateEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.SortOrder;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.episodeslist.EpisodesListFragment;
import de.danoeh.antennapod.ui.screen.feed.ItemSortDialog;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.Arrays;
import java.util.List;

public class SavedFragment extends EpisodesListFragment {
    public static final String TAG = "SavedFragment";
    private static final List<String> FILTER_VALUES = Arrays.asList(
            "", FeedItemFilter.UNPLAYED, FeedItemFilter.PAUSED, FeedItemFilter.DOWNLOADED);
    private static final List<Integer> FILTER_LABELS = Arrays.asList(R.string.saved_filter_all,
            R.string.saved_filter_unplayed, R.string.saved_filter_in_progress, R.string.saved_filter_offline);
    private static Pair<Integer, Integer> scrollPosition = null;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final View root = super.onCreateView(inflater, container, savedInstanceState);
        toolbar.inflateMenu(R.menu.saved);
        toolbar.setTitle(R.string.home_label);
        HomeTabs.attach(this, root, HomeTabs.TAB_SAVED);
        updateToolbar();
        updateFilterSubtitle();
        emptyView.setIcon(R.drawable.ic_bookmark);
        emptyView.setTitle(R.string.saved_empty_head);
        emptyView.setMessage(R.string.saved_empty_text);
        return root;
    }

    @Override
    protected FeedItemFilter getFilter() {
        String extra = UserPreferences.getSavedFilter();
        if (extra.isEmpty()) {
            return new FeedItemFilter(FeedItemFilter.IS_SAVED, FeedItemFilter.INCLUDE_ALL_FEED_STATES);
        }
        return new FeedItemFilter(FeedItemFilter.IS_SAVED, FeedItemFilter.INCLUDE_ALL_FEED_STATES, extra);
    }

    @Override
    protected String getFragmentTag() {
        return TAG;
    }

    @Override
    public void onPause() {
        super.onPause();
        scrollPosition = recyclerView.getScrollPosition();
    }

    @Override
    protected void onItemsFirstLoaded() {
        recyclerView.restoreScrollPosition(scrollPosition);
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (super.onMenuItemClick(item)) {
            return true;
        }
        if (item.getItemId() == R.id.saved_sort_item) {
            new SavedSortDialog().show(getChildFragmentManager(), "SortDialog");
            return true;
        } else if (item.getItemId() == R.id.saved_filter_item) {
            showFilterDialog();
            return true;
        }
        return false;
    }

    @NonNull
    @Override
    protected List<FeedItem> loadData() {
        return DBReader.getEpisodes(0, page * EPISODES_PER_PAGE, getFilter(), UserPreferences.getSavedSortOrder());
    }

    @NonNull
    @Override
    protected List<FeedItem> loadMoreData(int page) {
        return DBReader.getEpisodes((page - 1) * EPISODES_PER_PAGE, EPISODES_PER_PAGE, getFilter(),
                UserPreferences.getSavedSortOrder());
    }

    @Override
    protected int loadTotalItemCount() {
        return DBReader.getTotalEpisodeCount(getFilter());
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSavedItemsChanged(FeedItemEvent event) {
        for (FeedItem item : event.items) {
            if (item.isTagged(FeedItem.TAG_SAVED) && FeedItemEvent.indexOfItemWithId(episodes, item.getId()) < 0) {
                loadItems();
                return;
            }
        }
    }

    private int currentFilterIndex() {
        int index = FILTER_VALUES.indexOf(UserPreferences.getSavedFilter());
        return Math.max(index, 0);
    }

    private void updateFilterSubtitle() {
        int index = currentFilterIndex();
        toolbar.setSubtitle(index == 0 ? null : getString(FILTER_LABELS.get(index)));
    }

    private void showFilterDialog() {
        String[] labels = new String[FILTER_LABELS.size()];
        for (int i = 0; i < FILTER_LABELS.size(); i++) {
            labels[i] = getString(FILTER_LABELS.get(i));
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.filter)
                .setSingleChoiceItems(labels, currentFilterIndex(), (dialog, which) -> {
                    UserPreferences.setSavedFilter(FILTER_VALUES.get(which));
                    swipeActions.setFilter(getFilter());
                    updateFilterSubtitle();
                    loadItems();
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    public static class SavedSortDialog extends ItemSortDialog {
        @Override
        public void onCreate(@Nullable Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            sortOrder = UserPreferences.getSavedSortOrder();
        }

        @Override
        protected void populateList() {
            viewBinding.gridLayout.removeAllViews();
            onAddItem(R.string.sort_date_saved, SortOrder.SAVED_OLD_NEW, SortOrder.SAVED_NEW_OLD, false);
            onAddItem(R.string.date, SortOrder.DATE_OLD_NEW, SortOrder.DATE_NEW_OLD, false);
            onAddItem(R.string.feed_title, SortOrder.FEED_TITLE_A_Z, SortOrder.FEED_TITLE_Z_A, true);
            onAddItem(R.string.duration, SortOrder.DURATION_SHORT_LONG, SortOrder.DURATION_LONG_SHORT, true);
        }

        @Override
        protected void onSelectionChanged() {
            super.onSelectionChanged();
            UserPreferences.setSavedSortOrder(sortOrder);
            EventBus.getDefault().post(new FeedListUpdateEvent(0));
        }
    }
}
