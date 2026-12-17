package de.danoeh.antennapod.ui.screen.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.screen.InboxFragment;
import org.greenrobot.eventbus.EventBus;

import java.util.List;

public class WhatsNewFragment extends InboxFragment {
    public static final String TAG = "WhatsNewFragment";
    private static final int[] AGE_OPTIONS_DAYS = {7, 14, 30, 90, 0};
    private static final long DAY_MILLIS = 24L * 3600L * 1000L;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        final View root = super.onCreateView(inflater, container, savedInstanceState);
        toolbar.setTitle(R.string.home_label);
        toolbar.inflateMenu(R.menu.whats_new);
        HomeTabs.attach(this, root, HomeTabs.TAB_WHATS_NEW);
        emptyView.setTitle(R.string.whats_new_empty_head);
        emptyView.setMessage(R.string.whats_new_empty_text);
        return root;
    }

    @Override
    protected FeedItemFilter getFilter() {
        return new FeedItemFilter(FeedItemFilter.NEW).withPublishedAfter(getCutoff());
    }

    @Override
    protected String getFragmentTag() {
        return TAG;
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        if (super.onMenuItemClick(item)) {
            return true;
        }
        if (item.getItemId() == R.id.whats_new_age_item) {
            showAgeDialog();
            return true;
        } else if (item.getItemId() == R.id.whats_new_mark_older_item) {
            confirmMarkOlderAsReviewed();
            return true;
        }
        return false;
    }

    @NonNull
    @Override
    protected List<FeedItem> loadData() {
        return DBReader.getEpisodes(0, page * EPISODES_PER_PAGE, getFilter(), UserPreferences.getInboxSortedOrder());
    }

    @NonNull
    @Override
    protected List<FeedItem> loadMoreData(int page) {
        return DBReader.getEpisodes((page - 1) * EPISODES_PER_PAGE, EPISODES_PER_PAGE, getFilter(),
                UserPreferences.getInboxSortedOrder());
    }

    @Override
    protected int loadTotalItemCount() {
        return DBReader.getTotalEpisodeCount(getFilter());
    }

    private static long getCutoff() {
        int days = UserPreferences.getWhatsNewMaxAgeDays();
        return days <= 0 ? 0 : System.currentTimeMillis() - days * DAY_MILLIS;
    }

    private void showAgeDialog() {
        int current = UserPreferences.getWhatsNewMaxAgeDays();
        String[] labels = new String[AGE_OPTIONS_DAYS.length];
        int checked = 0;
        for (int i = 0; i < AGE_OPTIONS_DAYS.length; i++) {
            int days = AGE_OPTIONS_DAYS[i];
            labels[i] = days == 0 ? getString(R.string.whats_new_age_no_limit)
                    : getResources().getQuantityString(R.plurals.whats_new_age_days, days, days);
            if (days == current) {
                checked = i;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.whats_new_age_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    UserPreferences.setWhatsNewMaxAgeDays(AGE_OPTIONS_DAYS[which]);
                    swipeActions.setFilter(getFilter());
                    loadItems();
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }

    private void confirmMarkOlderAsReviewed() {
        int days = UserPreferences.getWhatsNewMaxAgeDays();
        if (days <= 0) {
            EventBus.getDefault().post(new MessageEvent(getString(R.string.whats_new_mark_older_unavailable)));
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.whats_new_mark_older_label)
                .setMessage(getResources().getQuantityString(R.plurals.whats_new_mark_older_confirmation, days, days))
                .setPositiveButton(R.string.confirm_label,
                        (dialog, which) -> DBWriter.removeNewFlagsPublishedBefore(getCutoff()))
                .setNegativeButton(R.string.cancel_label, null)
                .show();
    }
}
