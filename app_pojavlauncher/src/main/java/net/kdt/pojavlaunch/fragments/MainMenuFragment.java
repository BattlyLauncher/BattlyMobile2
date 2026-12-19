package net.kdt.pojavlaunch.fragments;

import static net.kdt.pojavlaunch.Tools.openPath;

import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.kdt.mcgui.mcVersionSpinner;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.profiles.ProfileIconCache;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.extra.ExtraListener;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.utils.BattlyHomeHubDialog;
import net.kdt.pojavlaunch.utils.BattlyQuickPlay;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsDiscovery;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInvites;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

public class MainMenuFragment extends Fragment {
    public static final String TAG = "MainMenuFragment";
    private mcVersionSpinner mVersionSpinner;
    private View mPlayButton;
    private TextView mPlayButtonTitle;
    private ProgressBar mPlayButtonProgress;
    private TextView mSelectedVersionLabel;
    private View mSkinButton;
    private HomePortrait portrait;
    private int metadataRequest;
    private long mLastPlayedAt;
    private final Runnable mRefreshLastPlayed = this::refreshLastPlayed;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener instanceChanged =
            (prefs, key) -> {
                if (LauncherPreferences.PREF_KEY_CURRENT_PROFILE.equals(key) && getView() != null)
                    getView().post(this::updateSelectedVersionLabel);
            };
    private View mBattlyWorldsNewBadge;
    private boolean mLaunchStarting;
    private LinearLayout quickRow;

    private final ExtraListener<Boolean> mLaunchUiResetListener = (key, value) -> {
        Tools.runOnUiThread(() -> {
            if (getContext() != null) BattlyQuickPlay.clear(requireContext());
            setPlayLoading(false);
        });
        return false;
    };

    private final StudioExport studioExport = new StudioExport(this);

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        studioExport.restore(savedInstanceState);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        studioExport.remember(outState);
    }

    public MainMenuFragment() {
        super(R.layout.fragment_launcher);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        FragmentActivity activity = requireActivity();
        portrait = new HomePortrait(view, studioExport);
        mSkinButton = view.findViewById(R.id.skin_button);
        mBattlyWorldsNewBadge = view.findViewById(R.id.battly_worlds_new_badge);
        View mDownloadButton = view.findViewById(R.id.install_jar_button);
        ImageButton mEditProfileButton = view.findViewById(R.id.edit_profile_button);
        mPlayButton = view.findViewById(R.id.play_button);
        mPlayButtonTitle = view.findViewById(R.id.play_button_title);
        mPlayButtonProgress = view.findViewById(R.id.play_button_progress);
        mSelectedVersionLabel = view.findViewById(R.id.selected_version_label);
        mVersionSpinner = view.findViewById(R.id.mc_version_spinner);
        quickRow = new LinearLayout(activity);
        quickRow.setVisibility(View.GONE);
        LinearLayout column = (LinearLayout) view.findViewById(R.id.bui_home_actions).getParent();
        column.addView(quickRow, LinearLayout.LayoutParams.MATCH_PARENT, LauncherUi.dp(activity, 44));
        PojavProfile.getPrefs(activity).registerOnSharedPreferenceChangeListener(accountChanged);
        LauncherPreferences.DEFAULT_PREF.registerOnSharedPreferenceChangeListener(instanceChanged);
        com.bumptech.glide.RequestManager art = com.bumptech.glide.Glide.with(this);
        art.load(R.drawable.bg_battly_custom_04).into((android.widget.ImageView) view.findViewById(R.id.skin_button_art));
        art.load(R.drawable.bg_battly_custom_02).into((android.widget.ImageView) view.findViewById(R.id.bui_appearance_art));
        art.load(R.drawable.bg_battly_custom_03).into((android.widget.ImageView) view.findViewById(R.id.bui_news_card_art));
        ((TextView) view.findViewById(R.id.bui_news_card_detail)).setText(R.string.battly_whats_new_title);
        view.findViewById(R.id.bui_news_card).setOnClickListener(v ->
                openFragment(LauncherNewsFragment.class, LauncherNewsFragment.TAG, null));
        view.findViewById(R.id.bui_appearance).setOnClickListener(v ->
                openFragment(BattlySkinManagerFragment.class, BattlySkinManagerFragment.TAG, null));
        ExtraCore.addExtraListener(ExtraConstants.LAUNCH_GAME_UI_RESET, mLaunchUiResetListener);

        mSkinButton.setOnClickListener(v -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            BattlyWorldsInvites.trackUsage(activity, "home_hub_opened", "home");
            MinecraftAccount account = PojavProfile.serviceProfile(activity);
            if (account == null || !account.isBattly()) {
                Tools.createStyledDialogBuilder(activity).setTitle(R.string.bui_worlds)
                        .setMessage(R.string.battlyworlds_login_required)
                        .setPositiveButton(android.R.string.ok, (d, which) ->
                                openFragment(SelectAuthFragment.class, SelectAuthFragment.TAG, null))
                        .setNegativeButton(android.R.string.cancel, null).show();
                return;
            }
            BattlyHomeHubDialog.openWorlds(activity, () -> refreshBattlyWorldsBadge(activity));
        });
        mDownloadButton.setOnClickListener(v -> openDownloadCenter());
        mEditProfileButton.setOnClickListener(v -> mVersionSpinner.performClick());
        mEditProfileButton.setOnLongClickListener(v -> {
            FragmentActivity currentActivity = getUsableActivity();
            if (currentActivity != null && mVersionSpinner != null) {
                mVersionSpinner.openProfileEditor(currentActivity);
            }
            return true;
        });
        mPlayButton.setOnClickListener(v -> beginPlay(null));
        updateSelectedVersionLabel();
    }

    private void beginPlay(@Nullable BattlyQuickPlay choice) {
        FragmentActivity launchActivity = getUsableActivity();
        if (launchActivity == null) return;
        if (mLaunchStarting) {
            return;
        }
        if (net.kdt.pojavlaunch.horizon.HorizonRuntime.isHorizon(LauncherProfiles.getCurrentProfile())) {
            if (choice == null) requestLaunch(null);
            return;
        }
        File optiFine = Tools.findEnabledMod("optifine");
        File embeddium = Tools.findEnabledMod("embeddium");
        if (optiFine != null && embeddium != null) {
            AlertDialog conflictDialog = Tools.createStyledDialogBuilder(launchActivity)
                    .setTitle(R.string.mod_conflict_optifine_embeddium_title)
                    .setMessage(R.string.mod_conflict_optifine_embeddium_message)
                    .setIcon(R.drawable.minecraft_tnt)
                    .setPositiveButton(R.string.mod_conflict_disable_embeddium, (dialog, which) -> {
                        if (Tools.disableMod(embeddium)) {
                            requestLaunch(choice);
                        } else {
                            Tools.showError(launchActivity, new IOException(
                                    "Could not disable " + embeddium.getName()));
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            Tools.styleDialog(conflictDialog);
            conflictDialog.show();
            return;
        }
        MinecraftProfile selectedProfile = LauncherProfiles.getCurrentProfile();
        String selectedVersion = selectedProfile == null ? null : selectedProfile.lastVersionId;
        if (!Tools.isValidString(selectedVersion)) {
            Toast.makeText(launchActivity, R.string.error_no_version, Toast.LENGTH_LONG).show();
            openFragment(DownloadVersionSelectorFragment.class,
                    DownloadVersionSelectorFragment.TAG, null);
            return;
        }
        requestLaunch(choice);
    }

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener accountChanged =
            (prefs, key) -> {
                if (getView() != null) getView().post(this::updateSelectedVersionLabel);
            };

    private void showQuickPlay(BattlyQuickPlay item) {
        FragmentActivity activity = getUsableActivity();
        if (item == null || activity == null || !item.current(activity)) return;
        quickRow.removeAllViews();
        quickRow.setVisibility(View.VISIBLE);
        boolean enabled = item.enabled();
        String id = item.destination();
        String title = id != null ? getString(R.string.bqp_target, id)
                : getString(enabled ? R.string.bqp_enabled : R.string.bqp_enable);
        TextView action = LauncherUi.label(activity, title, 13, LauncherUi.MINT);
        action.setCompoundDrawablesRelative(LauncherUi.icon(activity, R.drawable.bui_history,
                17, LauncherUi.MINT), null, null, null);
        action.setBackground(LauncherUi.shape(activity, 0, 0, 6));
        quickRow.addView(action, new LinearLayout.LayoutParams(0, -1, 1));
        View.OnClickListener settings = v -> {
            if (mLaunchStarting || getUsableActivity() == null || !item.current(activity)) return;
            Tools.createStyledDialogBuilder(activity).setTitle(R.string.bqp_title)
                    .setMessage(enabled ? R.string.bqp_forget_detail : R.string.bqp_detail)
                    .setPositiveButton(enabled ? R.string.bqp_forget : R.string.bqp_enable, (d, w) -> {
                        if (!item.toggle(activity, !enabled))
                            Toast.makeText(activity, R.string.bqp_unavailable, Toast.LENGTH_SHORT).show();
                        updateSelectedVersionLabel();
                    }).setNegativeButton(android.R.string.cancel, null).show();
        };
        if (id == null) {
            action.setOnClickListener(settings);
            return;
        }
        action.setOnClickListener(v -> {
            if (mLaunchStarting || mPlayButton == null || !item.current(activity)) return;
            beginPlay(item);
        });
        ImageButton options = new ImageButton(activity);
        options.setContentDescription(getString(R.string.bqp_title));
        options.setImageDrawable(LauncherUi.icon(activity, R.drawable.bui_settings, 18, LauncherUi.MUTED));
        options.setBackground(LauncherUi.shape(activity, 0, 0, 6));
        options.setOnClickListener(settings);
        quickRow.addView(options, LauncherUi.dp(activity, 44), -1);
    }

    private void requestLaunch(BattlyQuickPlay choice) {
        if (getUsableActivity() == null || mLaunchStarting) return;
        BattlyQuickPlay.clear(requireContext());
        if (choice != null && !choice.request(requireContext())) {
            Toast.makeText(requireContext(), R.string.bqp_unavailable, Toast.LENGTH_SHORT).show();
            updateSelectedVersionLabel();
            return;
        }
        setPlayLoading(true);
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
    }

    private void setPlayLoading(boolean loading) {
        mLaunchStarting = loading;
        if (loading) Tools.MAIN_HANDLER.removeCallbacks(mRefreshLastPlayed);
        if (mPlayButton != null) {
            mPlayButton.setEnabled(!loading);
            mPlayButton.setAlpha(loading ? 0.88f : 1f);
        }
        if (mPlayButtonTitle != null) {
            mPlayButtonTitle.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        }
        if (mPlayButtonProgress != null) {
            mPlayButtonProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (mSelectedVersionLabel != null) {
            mSelectedVersionLabel.setVisibility(View.VISIBLE);
            if (loading) {
                mSelectedVersionLabel.setText(R.string.launcher_starting_hint);
            } else {
                updateSelectedVersionLabel();
            }
        }
    }

    private void openDownloadCenter() {
        openFragment(DownloadCenterFragment.class, DownloadCenterFragment.TAG, null);
    }

    private void openCurrentProfileDirectory() {
        FragmentActivity activity = getUsableActivity();
        if (activity != null) openPath(activity, getCurrentProfileDirectory(), false);
    }

    private File getCurrentProfileDirectory() {
        String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE,
                null);
        if (!Tools.isValidString(currentProfile))
            return new File(Tools.DIR_GAME_NEW);
        LauncherProfiles.load();
        MinecraftProfile profileObject = LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
        if (profileObject == null)
            return new File(Tools.DIR_GAME_NEW);
        return Tools.getGameDirPath(profileObject);
    }

    private void updateSelectedVersionLabel() {
        if (mSelectedVersionLabel == null)
            return;
        LauncherProfiles.load();
        String currentProfile = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE,
                null);
        MinecraftProfile profile = currentProfile == null ? null
                : LauncherProfiles.mainProfileJson.profiles.get(currentProfile);
        if (profile == null && !LauncherProfiles.mainProfileJson.profiles.isEmpty()) {
            profile = LauncherProfiles.getCurrentProfile();
        }
        String versionName = profile == null ? null : profile.lastVersionId;
        if (net.kdt.pojavlaunch.horizon.HorizonRuntime.isHorizon(profile)) {
            versionName = "Horizon " + versionName;
        }

        if (MinecraftProfile.LATEST_RELEASE.equalsIgnoreCase(versionName)) {
            versionName = getString(R.string.profiles_latest_release);
        } else if (MinecraftProfile.LATEST_SNAPSHOT.equalsIgnoreCase(versionName)) {
            versionName = getString(R.string.profiles_latest_snapshot);
        }

        if (!Tools.isValidString(versionName)) {
            versionName = getString(R.string.launcher_version_unknown);
        }

        View root = getView();
        if (root == null || mLaunchStarting) return;
        int request = ++metadataRequest;
        quickRow.setVisibility(View.GONE);
        Tools.MAIN_HANDLER.removeCallbacks(mRefreshLastPlayed);
        mLastPlayedAt = 0L;
        TextView name = root.findViewById(R.id.bui_instance_name);
        TextView status = root.findViewById(R.id.bui_last);
        status.setText(R.string.bui_selected);
        mPlayButtonTitle.setText(R.string.launcher_execute);
        boolean empty = profile == null || !Tools.isValidString(profile.lastVersionId);
        String title = empty ? getString(R.string.bui_empty) :
                Tools.isValidString(profile.name) && !"(Default)".equalsIgnoreCase(profile.name)
                        ? profile.name : "Minecraft " + versionName;
        if (!title.contentEquals(name.getText())) {
            name.setText(title);
            net.kdt.pojavlaunch.utils.LauncherMotion.profileChanged(name, mSelectedVersionLabel);
        }
        net.kdt.pojavlaunch.utils.InstanceSummary info = new net.kdt.pojavlaunch.utils.InstanceSummary(profile);
        String version = info.version == null ? versionName : info.version;
        String details = ("Minecraft " + version).contentEquals(name.getText()) ? "Vanilla" : "Minecraft " + version;
        if (!info.loader.isEmpty()) details = "Minecraft " + version + "   ·   " + info.loader;
        final String metadata = details;
        mSelectedVersionLabel.setCompoundDrawablesRelative(
                net.kdt.pojavlaunch.utils.LauncherUi.icon(requireContext(),
                        ProfileIconCache.loaderIcon(profile, R.drawable.minecraft_grass_block), 16, 0), null, null, null);
        mSelectedVersionLabel.setText(empty ? getString(R.string.launcher_versions_button) : details);
        if (empty || net.kdt.pojavlaunch.horizon.HorizonRuntime.isHorizon(profile)) return;
        File dir = Tools.getGameDirPath(profile);
        MinecraftProfile selected = profile;
        android.content.Context app = requireContext().getApplicationContext();
        boolean isolated = Tools.isValidString(profile.gameDir);
        PojavApplication.sExecutorService.execute(() -> {
            String[] mods = new File(dir, "mods").list((d, file) -> file.toLowerCase(Locale.ROOT).endsWith(".jar"));
            long last = isolated ? new File(dir, "logs/latest.log").lastModified() : 0L;
            BattlyQuickPlay quick = BattlyQuickPlay.inspect(app, selected);
            Tools.runOnUiThread(() -> {
                if (getView() != root || request != metadataRequest || mLaunchStarting) return;
                if (mods != null && mods.length > 0) mSelectedVersionLabel.setText(metadata + "   ·   "
                        + mods.length + " " + getString(R.string.library_installed_mods));
                if (last > 0) {
                    mLastPlayedAt = last;
                    refreshLastPlayed();
                }
                showQuickPlay(quick);
            });
        });
    }

    private void refreshLastPlayed() {
        Tools.MAIN_HANDLER.removeCallbacks(mRefreshLastPlayed);
        View root = getView();
        if (root == null || !isResumed() || isHidden() || mLaunchStarting || mLastPlayedAt <= 0) return;

        long now = System.currentTimeMillis();
        LastPlayedTime time = new LastPlayedTime(mLastPlayedAt, now);
        CharSequence label = time.justNow ? getText(R.string.launcher_last_played_now)
                : DateUtils.getRelativeTimeSpanString(mLastPlayedAt, now, DateUtils.MINUTE_IN_MILLIS);
        TextView status = root.findViewById(R.id.bui_last);
        if (!TextUtils.equals(status.getText(), label)) status.setText(label);
        Tools.MAIN_HANDLER.postDelayed(mRefreshLastPlayed, time.refreshInMillis);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        refreshLastPlayed();
    }

    @Override
    public void onResume() {
        super.onResume();
        setPlayLoading(false);
        refreshLauncherProfileUi();
        portrait.refresh();
    }

    @Override
    public void onPause() {
        Tools.MAIN_HANDLER.removeCallbacks(mRefreshLastPlayed);
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        Tools.MAIN_HANDLER.removeCallbacks(mRefreshLastPlayed);
        mLastPlayedAt = 0L;
        metadataRequest++;
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.LAUNCH_GAME_UI_RESET, mLaunchUiResetListener);
        mPlayButton = null;
        quickRow = null;
        PojavProfile.getPrefs(requireContext()).unregisterOnSharedPreferenceChangeListener(accountChanged);
        mPlayButtonTitle = null;
        mPlayButtonProgress = null;
        mSelectedVersionLabel = null;
        portrait.close();
        portrait = null;
        mSkinButton = null;
        LauncherPreferences.DEFAULT_PREF.unregisterOnSharedPreferenceChangeListener(instanceChanged);
        mBattlyWorldsNewBadge = null;
        mVersionSpinner = null;
        super.onDestroyView();
    }

    @Nullable
    private FragmentActivity getUsableActivity() {
        FragmentActivity activity = getActivity();
        if (!isAdded() || activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        return activity;
    }

    private void openFragment(Class<? extends Fragment> fragmentClass, String tag, @Nullable Bundle arguments) {
        FragmentActivity activity = getUsableActivity();
        if (activity != null) Tools.swapFragment(activity, fragmentClass, tag, arguments);
    }

    public void refreshLauncherProfileUi() {
        if (mVersionSpinner != null) {
            mVersionSpinner.reloadProfiles();
        }
        updateSelectedVersionLabel();
        updateBattlySkinButton();
    }

    private void updateBattlySkinButton() {
        FragmentActivity activity = getUsableActivity();
        if (mSkinButton == null || activity == null) return;
        MinecraftAccount account = PojavProfile.serviceProfile(activity);
        boolean visible = account != null && account.isBattly();
        if (visible) refreshBattlyWorldsBadge();
        else mBattlyWorldsNewBadge.setVisibility(View.GONE);
    }

    private void refreshBattlyWorldsBadge() {
        if (!isAdded() || mBattlyWorldsNewBadge == null) return;
        BattlyWorldsDiscovery.updateBadge(mBattlyWorldsNewBadge);

    }

    private static void refreshBattlyWorldsBadge(FragmentActivity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        View badge = activity.findViewById(R.id.battly_worlds_new_badge);
        if (badge != null) {
            BattlyWorldsDiscovery.updateBadge(badge);

        }
    }

    private void runInstallerWithConfirmation(boolean isCustomArgs) {
        FragmentActivity activity = getUsableActivity();
        if (activity == null) return;
        if (ProgressKeeper.getTaskCount() == 0) {
            Tools.installMod(activity, isCustomArgs);
        } else {
            Toast.makeText(activity, R.string.launcher_wait_to_install, Toast.LENGTH_LONG).show();
        }
    }

    private void openSearch(int contentType) {
        openFragment(SearchModFragment.class, SearchModFragment.TAG,
                SearchModFragment.createArguments(contentType));
    }

}
