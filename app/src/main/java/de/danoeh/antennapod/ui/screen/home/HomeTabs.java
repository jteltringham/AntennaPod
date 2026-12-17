package de.danoeh.antennapod.ui.screen.home;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.tabs.TabLayout;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;

public final class HomeTabs {
    public static final int TAB_WHATS_NEW = 0;
    public static final int TAB_SAVED = 1;
    private static final String PREF_NAME = "PrefHomeTabs";
    private static final String PREF_LAST_TAB = "lastTab";

    private HomeTabs() {
    }

    public static Fragment createLastSelected(Context context) {
        int tab = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getInt(PREF_LAST_TAB, TAB_WHATS_NEW);
        return tab == TAB_SAVED ? new SavedFragment() : new WhatsNewFragment();
    }

    public static void attach(Fragment fragment, View root, int selectedTab) {
        Context context = fragment.requireContext();
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
                .putInt(PREF_LAST_TAB, selectedTab).apply();
        TabLayout tabs = new TabLayout(context);
        tabs.addTab(tabs.newTab().setText(R.string.whats_new_label), selectedTab == TAB_WHATS_NEW);
        tabs.addTab(tabs.newTab().setText(R.string.saved_label), selectedTab == TAB_SAVED);
        AppBarLayout appBar = root.findViewById(R.id.appbar);
        appBar.addView(tabs, 1, new AppBarLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == selectedTab || !(fragment.getActivity() instanceof MainActivity)) {
                    return;
                }
                MainActivity activity = (MainActivity) fragment.getActivity();
                activity.loadFragment(tab.getPosition() == TAB_SAVED ? new SavedFragment() : new WhatsNewFragment());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }
}
