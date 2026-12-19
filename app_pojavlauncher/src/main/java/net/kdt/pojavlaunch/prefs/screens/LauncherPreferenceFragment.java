package net.kdt.pojavlaunch.prefs.screens;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceGroupAdapter;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;
import androidx.preference.SeekBarPreference;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

/**
 * Preference for the main screen, any sub-screen should inherit this class for
 * consistent behavior,
 * overriding only onCreatePreferences
 */
public class LauncherPreferenceFragment extends PreferenceFragmentCompat
        implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String SETTINGS_HEADER_KEY = "settings_panel_header";
    private static final String BATTLY_PLUS_KEY = "battly_plus_screen";
    private static final int SETTINGS_SIDE_PADDING_DP = 24;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        view.setBackground(null);
        RecyclerView listView = getListView();
        listView.setClipToPadding(false);
        listView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listView.setPadding(dpToPx(SETTINGS_SIDE_PADDING_DP), dpToPx(8), dpToPx(SETTINGS_SIDE_PADDING_DP), dpToPx(28));
        if (inHub()) {
            listView.setPadding(0, 0, 0, dpToPx(12));
            setDivider(new android.graphics.drawable.ColorDrawable(0x20ffffff));
            setDividerHeight(1);
        }
        stylePreferenceTree(getPreferenceScreen());
    }

    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_main);
    }

    @Override
    public void onResume() {
        super.onResume();
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if (sharedPreferences != null)
            sharedPreferences.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public void onPause() {
        SharedPreferences sharedPreferences = getPreferenceManager().getSharedPreferences();
        if (sharedPreferences != null)
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String s) {
        LauncherPreferences.loadPreferences(getContext());
    }

    protected Preference requirePreference(CharSequence key) {
        Preference preference = findPreference(key);
        if (preference != null)
            return preference;
        throw new IllegalStateException("Preference " + key + " is null");
    }

    @SuppressWarnings("unchecked")
    protected <T extends Preference> T requirePreference(CharSequence key, Class<T> preferenceClass) {
        Preference preference = requirePreference(key);
        if (preferenceClass.isInstance(preference))
            return (T) preference;
        throw new IllegalStateException(
                "Preference " + key + " is not an instance of " + preferenceClass.getSimpleName());
    }

    @Override
    @SuppressLint("RestrictedApi") // Custom row styling requires binding the public PreferenceScreen adapter.
    protected RecyclerView.Adapter<?> onCreateAdapter(PreferenceScreen preferenceScreen) {
        stylePreferenceTree(preferenceScreen);
        return new PreferenceGroupAdapter(preferenceScreen) {
            @Override
            public void onBindViewHolder(@NonNull PreferenceViewHolder holder, int position) {
                super.onBindViewHolder(holder, position);
                Preference preference = getItem(position);
                if (preference != null) {
                    boolean isFirstInCategory = false;
                    boolean isLastInCategory = false;

                    if (!(preference instanceof PreferenceCategory) && !isSettingsHeader(preference)) {
                        Preference prev = position > 0 ? getItem(position - 1) : null;
                        Preference next = position < getItemCount() - 1 ? getItem(position + 1) : null;

                        isFirstInCategory = (prev == null || prev instanceof PreferenceCategory
                                || isSettingsHeader(prev));
                        isLastInCategory = (next == null || next instanceof PreferenceCategory
                                || isSettingsHeader(next));
                    }

                    if (inHub() && "graphicsProfile".equals(preference.getKey()) && LauncherPreferenceFragment.this instanceof LauncherPreferenceVideoFragment) {
                        ((LauncherPreferenceVideoFragment) LauncherPreferenceFragment.this).bindProfiles(
                                (android.widget.LinearLayout) holder.itemView, (androidx.preference.ListPreference) preference);
                    } else {
                        stylePreferenceRow(holder, preference, isFirstInCategory, isLastInCategory);
                    }
                }
            }
        };
    }

    protected boolean inHub() {
        return getParentFragment() instanceof net.kdt.pojavlaunch.fragments.SettingsHubFragment;
    }

    private void stylePreferenceTree(@Nullable Preference preference) {
        if (preference == null) {
            return;
        }

        if (preference instanceof androidx.preference.EditTextPreference) {
            ((androidx.preference.EditTextPreference) preference).setDialogLayoutResource(R.layout.dialog_bui_preference_edit);
        }

        if (inHub() && "graphicsProfile".equals(preference.getKey())) {
            preference.setLayoutResource(R.layout.preference_graphics_profiles);
        } else if (inHub() && "resolutionRatio".equals(preference.getKey())) {
            preference.setLayoutResource(R.layout.preference_hub_resolution);
        } else if (preference instanceof PreferenceCategory) {
            preference.setLayoutResource(R.layout.preference_battly_category);
        } else if (isSettingsHeader(preference)) {
            preference.setLayoutResource(R.layout.preference_battly_header);
            preference.setSelectable(false);
            preference.setIconSpaceReserved(false);
        } else if (!(preference instanceof SeekBarPreference)) {
            preference.setLayoutResource(inHub() ? R.layout.preference_hub : R.layout.preference_battly_item);
            preference.setIconSpaceReserved(preference.getIcon() != null);
        } else {
            preference.setIconSpaceReserved(preference.getIcon() != null);
        }

        if (preference instanceof PreferenceGroup) {
            PreferenceGroup group = (PreferenceGroup) preference;
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                stylePreferenceTree(group.getPreference(i));
            }
        }
    }

    private void stylePreferenceRow(@NonNull PreferenceViewHolder holder, @NonNull Preference preference,
            boolean isFirst, boolean isLast) {
        View itemView = holder.itemView;
        ViewGroup.LayoutParams rawLayoutParams = itemView.getLayoutParams();
        RecyclerView.LayoutParams layoutParams = rawLayoutParams instanceof RecyclerView.LayoutParams
                ? (RecyclerView.LayoutParams) rawLayoutParams
                : new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);

        TextView titleView = (TextView) holder.findViewById(android.R.id.title);
        TextView summaryView = (TextView) holder.findViewById(android.R.id.summary);
        View iconFrame = holder.findViewById(android.R.id.icon_frame);
        ImageView iconView = (ImageView) holder.findViewById(android.R.id.icon);

        if (preference instanceof PreferenceCategory) {
            itemView.setBackground(null);
            itemView.setPadding(0, 0, 0, 0);
            layoutParams.topMargin = dpToPx(inHub() ? 8 : 24);
            if (inHub() && this instanceof LauncherPreferenceVideoFragment) {
                layoutParams.height = 0;
                layoutParams.bottomMargin = 0;
                layoutParams.topMargin = 0;
                itemView.setLayoutParams(layoutParams);
                return;
            }
            layoutParams.bottomMargin = dpToPx(4);
            if (titleView != null) {
                titleView.setAllCaps(true);
                titleView.setLetterSpacing(0.05f);
                titleView.setTextColor(0xFF8ED2E5);
                titleView.setTextSize(13);
            }
            if (summaryView != null) {
                summaryView.setVisibility(View.GONE);
            }
        } else if (isSettingsHeader(preference)) {
            itemView.setBackground(null);
            itemView.setPadding(0, 0, 0, 0);
            layoutParams.topMargin = dpToPx(4);
            layoutParams.bottomMargin = dpToPx(6);
            if (titleView != null) {
                titleView.setTextColor(0xFFFFFFFF);
            }
            if (summaryView != null) {
                summaryView.setTextColor(0xFFC7D4DF);
            }
            if (iconFrame != null) {
                iconFrame.setVisibility(View.GONE);
            }
        } else {
            if (inHub()) {
                itemView.setBackground(net.kdt.pojavlaunch.utils.LauncherUi.shape(requireContext(), 0, 0, 0));
                layoutParams.bottomMargin = 0;
            } else if (isFirst && isLast) {
                itemView.setBackgroundResource(R.drawable.bg_battly_settings_item_single);
                layoutParams.bottomMargin = 0;
            } else if (isFirst) {
                itemView.setBackgroundResource(R.drawable.bg_battly_settings_item_top);
                layoutParams.bottomMargin = dpToPx(1);
            } else if (isLast) {
                itemView.setBackgroundResource(R.drawable.bg_battly_settings_item_bottom);
                layoutParams.bottomMargin = 0;
            } else {
                itemView.setBackgroundResource(R.drawable.bg_battly_settings_item_middle);
                layoutParams.bottomMargin = dpToPx(1);
            }

            layoutParams.topMargin = 0;
            if (titleView != null) {
                titleView.setAllCaps(false);
                titleView.setLetterSpacing(0f);
                titleView.setTextColor(BATTLY_PLUS_KEY.equals(preference.getKey()) ? 0xFFFFD95A : 0xFFFFFFFF);
            }
            if (summaryView != null) {
                summaryView.setTextColor(BATTLY_PLUS_KEY.equals(preference.getKey()) ? 0xFFFFEDB0 : 0xFFC7D4DF);
            }
            if (iconFrame != null) {
                if (preference.getIcon() == null) {
                    iconFrame.setVisibility(View.GONE);
                } else {
                    iconFrame.setVisibility(View.VISIBLE);
                    if (iconView != null) {
                        if (BATTLY_PLUS_KEY.equals(preference.getKey())) {
                            iconView.clearColorFilter();
                        } else {
                            iconView.setColorFilter(0xFFFFFFFF);
                        }
                    }
                }
            }
        }
        if (inHub() && "renderer".equals(preference.getKey()) && summaryView != null) {
            android.widget.LinearLayout bar = (android.widget.LinearLayout) itemView;
            if (summaryView.getParent() != bar) {
                ((ViewGroup) summaryView.getParent()).removeView(summaryView);
                bar.addView(summaryView, new android.widget.LinearLayout.LayoutParams(
                        dpToPx(168), dpToPx(35)));
            }
            summaryView.setGravity(android.view.Gravity.CENTER_VERTICAL);
            summaryView.setTextSize(12);
            summaryView.setTextColor(0xfff0f7fa);
            summaryView.setBackground(net.kdt.pojavlaunch.utils.LauncherUi.shape(requireContext(),
                    0xff172328, 0x35ffffff, 6));
            summaryView.setPadding(dpToPx(10), 0, dpToPx(10), 0);
            summaryView.setCompoundDrawablesRelative(null, null,
                    net.kdt.pojavlaunch.utils.LauncherUi.icon(requireContext(), R.drawable.bui_chevron_down, 14, 0), null);
        }
        if (titleView != null && net.kdt.pojavlaunch.utils.NewFeatureBadge.isNewPreference(preference.getKey())) {
            titleView.setSingleLine(false);
            titleView.setText(net.kdt.pojavlaunch.utils.NewFeatureBadge.title(
                    titleView.getContext(), preference.getTitle()));
        }
        itemView.setLayoutParams(layoutParams);
    }

    private boolean isSettingsHeader(@NonNull Preference preference) {
        return SETTINGS_HEADER_KEY.equals(preference.getKey());
    }

    private int dpToPx(int dp) {
        return Math.round(dp * requireContext().getResources().getDisplayMetrics().density);
    }
}
