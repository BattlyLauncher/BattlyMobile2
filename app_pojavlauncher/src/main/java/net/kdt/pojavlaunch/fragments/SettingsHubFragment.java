package net.kdt.pojavlaunch.fragments;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.prefs.screens.*;
import net.kdt.pojavlaunch.utils.BattlyPlayBilling;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsHubFragment extends Fragment implements PreferenceFragmentCompat.OnPreferenceStartFragmentCallback {
    private static final class Section {
        final int label, icon, xml;
        final Class<? extends Fragment> screen;

        Section(int label, int icon, int xml, Class<? extends Fragment> screen) {
            this.label = label;
            this.icon = icon;
            this.xml = xml;
            this.screen = screen;
        }
    }

    private static final Section[] PAGES = {
            new Section(R.string.battly_plus_title, R.drawable.logo, 0, BattlyPlusFragment.class),
            new Section(R.string.presencex_name, R.drawable.ic_presencex_discord, R.xml.pref_presencex, LauncherPreferencePresenceXFragment.class),
            new Section(R.string.bui_video, R.drawable.bui_monitor, R.xml.pref_video, LauncherPreferenceVideoFragment.class),
            new Section(R.string.bui_controls, R.drawable.bui_gamepad_2, R.xml.pref_control, LauncherPreferenceControlFragment.class),
            new Section(R.string.bui_java, R.drawable.bui_cpu, R.xml.pref_java, LauncherPreferenceJavaFragment.class),
            new Section(R.string.bui_worlds, R.drawable.bui_globe, R.xml.pref_battlyworlds, LauncherPreferenceBattlyWorldsFragment.class),
            new Section(R.string.bui_appearance, R.drawable.bui_palette, 0, BackgroundSettingsFragment.class),
            new Section(R.string.bui_maintenance, R.drawable.bui_wrench, R.xml.pref_maintenance, LauncherMaintenanceFragment.class),
            new Section(R.string.preference_experimental_title, R.drawable.bui_flask_conical, R.xml.pref_experimental, LauncherPreferenceExperimentalFragment.class),
            new Section(R.string.preference_misc_title, R.drawable.bui_sliders_horizontal, R.xml.pref_misc, LauncherPreferenceMiscellaneousFragment.class),
            new Section(R.string.launcher_open_credits, R.drawable.bui_heart, 0, CreditsFragment.class)
    };

    private static final String ARG_SECTION = "section";

    public static void openBattlyPlus(FragmentActivity activity) {
        openSection(activity, BattlyPlusFragment.class);
    }

    public static void openCredits(FragmentActivity activity) {
        openSection(activity, CreditsFragment.class);
    }

    static void openAppearance(FragmentActivity activity) {
        openSection(activity, BackgroundSettingsFragment.class);
    }

    private static void openSection(FragmentActivity activity, Class<? extends Fragment> screen) {
        Fragment visible = activity.getSupportFragmentManager().findFragmentById(R.id.container_fragment);
        if (visible instanceof SettingsHubFragment && visible.getView() != null) {
            SettingsHubFragment hub = (SettingsHubFragment) visible;
            hub.selectTab(pageFor(screen.getName()), null);
            return;
        }
        Bundle args = new Bundle();
        args.putString(ARG_SECTION, screen.getName());
        Tools.swapFragment(activity, SettingsHubFragment.class, LauncherActivity.SETTING_FRAGMENT_TAG, args);
    }

    private static int pageFor(String screen) {
        for (int i = 0; i < PAGES.length; i++) {
            if (PAGES[i].screen.getName().equals(screen)) return i;
        }
        return -1;
    }

    private int current;
    private CharSequence detailTitle;
    private final OnBackPressedCallback detailBack = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() {
            select(current, null);
        }
    };
    private final List<TextView> tabs = new ArrayList<>();
    private final List<Result> searchIndex = new ArrayList<>();
    private static final class Result {
        final int page;
        final String key, text;
        Result(int page, String key, String text) {
            this.page = page;
            this.key = key;
            this.text = text;
        }
    }

    public SettingsHubFragment() {
        super(R.layout.fragment_settings_hub);
    }

    @Override public void onViewCreated(@NonNull View view, Bundle state) {
        if (state != null) {
            // Older versions saved a numeric index, which changed when General was removed.
            Fragment restored = getChildFragmentManager().findFragmentById(R.id.bui_content);
            String fallback = restored == null ? null : restored.getClass().getName();
            if (LauncherPreferenceFragment.class.getName().equals(fallback)) {
                fallback = LauncherPreferenceMiscellaneousFragment.class.getName();
            }
            current = Math.max(0, pageFor(state.getString(ARG_SECTION, fallback)));
        }
        else if (getArguments() != null
                && getChildFragmentManager().findFragmentById(R.id.bui_content) == null) {
            current = Math.max(0, pageFor(getArguments().getString(ARG_SECTION)));
        }
        LinearLayout sidebar = view.findViewById(R.id.bui_settings_tabs);
        EditText search = view.findViewById(R.id.bui_search);
        if (getResources().getConfiguration().screenWidthDp < 715) search.setHint(R.string.bui_search);
        for (int i = 0; i < PAGES.length; i++) {
            int index = i;
            Section page = PAGES[i];
            TextView t = LauncherUi.rail(sidebar, page.label, page.icon, page.icon == R.drawable.logo);
            t.setOnClickListener(v -> selectTab(index, null));
            tabs.add(t);
        }
        search.setOnEditorActionListener((v, action, event) -> {
            Tools.hideKeyboard(v);
            return true;
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { showMatches(s.toString().trim()); }
        });
        view.findViewById(R.id.bui_reset).setOnClickListener(v -> Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.bui_reset).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.search_filter_reset, (d, which) -> resetVideo()).show());
        view.findViewById(R.id.bui_custom).setOnClickListener(v -> {
            Fragment fragment = getChildFragmentManager().findFragmentById(R.id.bui_content);
            if (fragment instanceof LauncherPreferenceVideoFragment) {
                Preference pref = ((LauncherPreferenceVideoFragment) fragment).findPreference("graphicsProfile");
                if (pref != null && pref.isEnabled() && pref.isSelectable()) {
                    ((LauncherPreferenceVideoFragment) fragment).onDisplayPreferenceDialog(pref);
                }
            }
        });
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), detailBack);
        view.findViewById(R.id.bui_subpage_back).setOnClickListener(v -> select(current, null));
        if (state != null) detailTitle = state.getCharSequence("detailTitle");
        Fragment child = getChildFragmentManager().findFragmentById(R.id.bui_content);
        if (detailTitle != null && (child instanceof LauncherPreferenceFragment
                || child instanceof BattlyIconSettingsFragment)) {
            showPage(current, null, child.getClass(), detailTitle, child.getArguments());
        } else {
            select(current, null);
        }
    }

    private void resetVideo() {
        if (getView() == null || PAGES[current].screen != LauncherPreferenceVideoFragment.class
                || getChildFragmentManager().isStateSaved()) return;
        android.content.SharedPreferences.Editor edit = LauncherPreferences.DEFAULT_PREF.edit();
        for (String key : new String[]{"renderer", "graphicsProfile", "ignoreNotch", "resolutionRatio",
                "sustainedPerformance", "alternate_surface", "force_vsync", "vsync_in_zink"}) edit.remove(key);
        edit.apply();
        LauncherPreferences.loadPreferences(requireContext());
        getChildFragmentManager().beginTransaction().replace(R.id.bui_content, LauncherPreferenceVideoFragment.class, null).commit();
    }

    private void selectTab(int page, String focus) {
        if (page < 0 || getChildFragmentManager().isStateSaved()) return;
        EditText search = requireView().findViewById(R.id.bui_search);
        search.setText("");
        Tools.hideKeyboard(search);
        search.clearFocus();
        if ("app_icons".equals(focus)) openIcons();
        else select(page, focus);
    }

    void openIcons() {
        showPage(pageFor(BattlyPlusFragment.class.getName()), null, BattlyIconSettingsFragment.class,
                getString(R.string.battly_plus_feature_app_icons_title), null);
    }

    private void select(int page, String focus) {
        showPage(page, focus, PAGES[page].screen, null, null);
    }

    private void showPage(int page, String focus, Class<? extends Fragment> screen,
                          CharSequence detail, Bundle args) {
        if (getView() == null || getChildFragmentManager().isStateSaved()) return;
        current = page;
        detailTitle = detail;
        detailBack.setEnabled(detail != null);
        View root = requireView();
        for (int i = 0; i < tabs.size(); i++) LauncherUi.mark(tabs.get(i), i == page);
        View selected = tabs.get(page);
        OneShotPreDrawListener.add(selected, () -> {
            if (selected.isSelected()) {
                selected.requestRectangleOnScreen(new Rect(0, 0, selected.getWidth(), selected.getHeight()), true);
            }
        });
        root.findViewById(R.id.bui_subpage_back).setVisibility(detail == null ? View.GONE : View.VISIBLE);
        ((TextView) root.findViewById(R.id.bui_heading)).setText(detail != null ? detail : getString(PAGES[page].label));
        boolean video = screen == LauncherPreferenceVideoFragment.class;
        root.findViewById(R.id.bui_custom).setVisibility(video ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.bui_reset).setVisibility(video ? View.VISIBLE : View.GONE);
        Fragment active = getChildFragmentManager().findFragmentById(R.id.bui_content);
        if (active == null || active.getClass() != screen) {
            if (active != null) {
                net.kdt.pojavlaunch.utils.LauncherMotion.section(root.findViewById(R.id.bui_content));
            }
            getChildFragmentManager().beginTransaction().replace(R.id.bui_content, screen, args)
                    .runOnCommit(() -> focusOption(focus)).commit();
        } else focusOption(focus);
    }

    private void focusOption(String key) {
        if (key == null || getView() == null) return;
        Fragment child = getChildFragmentManager().findFragmentById(R.id.bui_content);
        if (child instanceof PreferenceFragmentCompat) ((PreferenceFragmentCompat) child).scrollToPreference(key);
        if (child instanceof BackgroundSettingsFragment) ((BackgroundSettingsFragment) child).focusOption(key);
    }

    private void buildIndex() {
        String androidNs = "http://schemas.android.com/apk/res/android";
        for (int i = 0; i < PAGES.length; i++) {
            Section page = PAGES[i];
            String terms = getString(page.label);
            if (page.screen == BattlyPlusFragment.class) {
                terms += " Battly Plus";
                searchIndex.add(new Result(i, "app_icons", getString(R.string.battly_plus_feature_app_icons_title)));
                if (BattlyPlayBilling.supported()) {
                    terms += " " + getString(R.string.battly_play_membership)
                            + " " + getString(R.string.battly_play_subscribe)
                            + " " + getString(R.string.battly_play_restore)
                            + " " + getString(R.string.battly_play_manage);
                }
            } else if (page.screen == CreditsFragment.class) {
                terms += " " + getString(R.string.settings_credits_studio)
                        + " " + getString(R.string.settings_credits_contributors)
                        + " " + getString(R.string.credits_license_title);
            }
            searchIndex.add(new Result(i, null, terms));
            if (page.screen == BackgroundSettingsFragment.class) {
                searchIndex.add(new Result(i, HomePortrait.VISIBLE, getString(R.string.home_skin_show)));
                searchIndex.add(new Result(i, HomePortrait.RANDOM, getString(R.string.home_skin_random)));
                searchIndex.add(new Result(i, HomePortrait.ANIMATE, getString(R.string.home_skin_animate)));
                searchIndex.add(new Result(i, "background", getString(R.string.battly_background_settings_title)));
                searchIndex.add(new Result(i, "animated", getString(R.string.battly_background_animated_plus)));
                searchIndex.add(new Result(i, "custom", getString(R.string.battly_background_custom_file)));
            }
            if (page.xml == 0) continue;
            if (page.xml == R.xml.pref_presencex) {
                searchIndex.add(new Result(i, "presencex_link", getString(R.string.presencex_intro_title)));
            }
            try (android.content.res.XmlResourceParser xml = getResources().getXml(page.xml)) {
                while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (xml.getEventType() != org.xmlpull.v1.XmlPullParser.START_TAG) continue;
                    int title = xml.getAttributeResourceValue(androidNs, "title", 0);
                    String key = xml.getAttributeValue(androidNs, "key");
                    if ("select_battly_background".equals(key)) continue;
                    if (key != null && title != 0) searchIndex.add(new Result(i, key, getString(title)));
                }
            } catch (java.io.IOException | org.xmlpull.v1.XmlPullParserException e) {
                android.util.Log.w("Settings", "Cannot index settings", e);
            }
        }
    }

    private void showMatches(String query) {
        if (getView() == null) return;
        requireView().findViewById(R.id.bui_results_scroll).setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        requireView().findViewById(R.id.bui_content).setVisibility(query.isEmpty() ? View.VISIBLE : View.GONE);
        LinearLayout results = requireView().findViewById(R.id.bui_results);
        results.removeAllViews();
        if (query.isEmpty()) return;
        if (searchIndex.isEmpty()) buildIndex();
        for (Result result : searchIndex) {
            String terms = result.text + " " + ("allocation".equals(result.key) ? "RAM" : "");
            if (!terms.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
            Section page = PAGES[result.page];
            TextView row = LauncherUi.rail(results, page.label, page.icon, page.icon == R.drawable.logo);
            if (result.key != null) row.setText(getString(page.label) + "  /  " + result.text);
            row.setOnClickListener(v -> selectTab(result.page, result.key));
        }
        if (results.getChildCount() == 0) {
            LauncherUi.rail(results, R.string.bui_no_results, R.drawable.bui_search, false);
        }
    }

    @Override public boolean onPreferenceStartFragment(@NonNull PreferenceFragmentCompat caller,
                                                        @NonNull Preference pref) {
        if (pref.getFragment() == null) return false;
        int page = pageFor(pref.getFragment());
        if (page >= 0) {
            select(page, null);
            return true;
        }
        Class<? extends Fragment> type = androidx.fragment.app.FragmentFactory.loadFragmentClass(
                requireContext().getClassLoader(), pref.getFragment());
        if (LauncherPreferenceFragment.class.isAssignableFrom(type)) {
            showPage(current, null, type, pref.getTitle(), pref.getExtras());
        } else {
            Tools.swapFragment(requireActivity(), type, pref.getFragment(), pref.getExtras());
        }
        return true;
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(ARG_SECTION, PAGES[current].screen.getName());
        out.putCharSequence("detailTitle", detailTitle);
    }

    @Override public void onDestroyView() {
        tabs.clear();
        searchIndex.clear();
        super.onDestroyView();
    }
}
