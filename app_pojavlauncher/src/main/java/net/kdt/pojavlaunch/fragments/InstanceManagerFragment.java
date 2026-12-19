package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.gamepad.GamepadMapStore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.profiles.ProfileIconCache;
import net.kdt.pojavlaunch.utils.ControllerProfileManager;
import net.kdt.pojavlaunch.utils.ContentProfileManager;
import net.kdt.pojavlaunch.utils.CrashAnalysisEngine;
import net.kdt.pojavlaunch.utils.InstanceManager;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.ModpackLifecycleManager;
import net.kdt.pojavlaunch.utils.RestorePoints;
import net.kdt.pojavlaunch.utils.WorldManager;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

public class InstanceManagerFragment extends Fragment {
    public static final String TAG = "InstanceManagerFragment";
    private static final String STATE_MANAGED_KEY = "managed_instance_key";
    private static final int ACTION_HISTORY = -1;

    private LinearLayout mContainer;
    private InstanceCover mCover;
    private String mManagedKey;
    private TextView mStatus;
    private Button mImportButton;
    private int mLoadGeneration;
    private String mPendingExportKey;
    private int diagnosisRequest;
    private String mPendingWorldProfileKey;
    private WorldManager.WorldInfo mPendingWorldExport;

    private final ActivityResultLauncher<String> mImportInstance = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::importInstance);
    private final ActivityResultLauncher<String> mExportInstance = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/zip"), this::exportInstance);
    private final ActivityResultLauncher<String> mImportWorld = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::importWorld);
    private final ActivityResultLauncher<String> mExportWorld = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/zip"), this::exportWorld);
    private final ActivityResultLauncher<String> mCoverPicker = InstanceCover.picker(this);

    public InstanceManagerFragment() {
        super(R.layout.fragment_instance_manager);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mContainer = view.findViewById(R.id.instance_manager_container);
        mStatus = view.findViewById(R.id.instance_manager_status);
        mImportButton = view.findViewById(R.id.instance_import_button);
        view.findViewById(R.id.bui_back_to_instances).setOnClickListener(v -> bindInstances());
        view.findViewById(R.id.bui_download_version).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), DownloadVersionSelectorFragment.class,
                        DownloadVersionSelectorFragment.TAG, null));
        mImportButton.setOnClickListener(v -> mImportInstance.launch("application/zip"));
        mCover = InstanceCover.bind(this, mCoverPicker, null);
        bindInstances(savedInstanceState == null ? mManagedKey : savedInstanceState.getString(STATE_MANAGED_KEY));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_MANAGED_KEY, mManagedKey);
    }

    @Override
    public void onDestroyView() {
        mLoadGeneration++;
        mContainer = null;
        mStatus = null;
        mImportButton = null;
        super.onDestroyView();
    }

    private void bindInstances() {
        bindInstances(null);
    }

    private void bindInstances(@Nullable String restoreKey) {
        if (mContainer == null) return;
        Context context = requireContext().getApplicationContext();
        mManagedKey = restoreKey;
        mCover.select(context, restoreKey);
        View root = requireView();
        mImportButton.setVisibility(View.VISIBLE);
        mStatus.setVisibility(View.VISIBLE);
        root.<TextView>findViewById(R.id.bui_instance_heading).setText(R.string.bui_instances);
        root.findViewById(R.id.bui_back_to_instances).setVisibility(View.GONE);
        root.findViewById(R.id.bui_download_version).setVisibility(View.VISIBLE);
        final int generation = ++mLoadGeneration;
        if (mContainer.getChildCount() == 0) mStatus.setText(R.string.instance_manager_loading);
        PojavApplication.sExecutorService.execute(() -> {
            List<InstanceManager.InstanceRecord> records = InstanceManager.list();
            Map<String, File> covers = new HashMap<>();
            for (InstanceManager.InstanceRecord record : records) {
                File cover = InstanceCover.file(context, record.key);
                if (cover.isFile()) covers.put(record.key, cover);
            }
            Tools.runOnUiThread(() -> {
                if (!isAdded() || generation != mLoadGeneration) return;
                if (restoreKey != null) {
                    for (InstanceManager.InstanceRecord record : records) {
                        if (restoreKey.equals(record.key)) {
                            renderActionsPanel(record);
                            return;
                        }
                    }
                    mManagedKey = null;
                    mCover.select(context, null);
                }
                renderInstances(records, covers, generation);
            });
        });
    }

    private void renderInstances(List<InstanceManager.InstanceRecord> records, Map<String, File> covers, int generation) {
        mContainer.removeAllViews();
        mStatus.setText(R.string.instance_manager_current_hint);
        String selectedKey = LauncherPreferences.DEFAULT_PREF.getString(
                LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        Map<String, TextView> pendingSizeLabels = new HashMap<>();
        for (InstanceManager.InstanceRecord record : records) {
            boolean selected = record.key.equals(selectedKey);
            TextView subtitle = addInstanceCard(record, selected, records.size() > 1, covers.get(record.key));
            if (InstanceManager.getCachedDirectorySize(record.gameDirectory()) < 0L) {
                pendingSizeLabels.put(record.key, subtitle);
            }
        }
        LauncherMotion.cards(mContainer);
        if (!pendingSizeLabels.isEmpty()) {
            loadInstanceSizes(records, pendingSizeLabels, generation);
        }
    }

    private String displayName(InstanceManager.InstanceRecord record) {
        String name = firstNonEmpty(record.profile.name, record.profile.lastVersionId, getString(R.string.global_default));
        return "(Default)".equalsIgnoreCase(name) ? getString(R.string.global_default) : name;
    }

    private TextView addInstanceCard(InstanceManager.InstanceRecord record, boolean selected,
                                     boolean canDelete, @Nullable File cover) {
        LinearLayout card = new LinearLayout(requireContext());
        boolean inline = getResources().getConfiguration().screenWidthDp >= 620
                && getResources().getConfiguration().fontScale <= 1.15f;
        card.setOrientation(inline ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(11), dp(12), dp(11));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, 0, 0, dp(10));

        LinearLayout identity = new LinearLayout(requireContext());
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.setOrientation(LinearLayout.HORIZONTAL);
        ImageView profileIcon = new ImageView(requireContext());
        profileIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profileIcon.setImageDrawable(ProfileIconCache.fetchProfileIcon(getResources(), record.key, record.profile));
        profileIcon.setBackgroundResource(R.drawable.bui_surface);
        profileIcon.setClipToOutline(true);
        LinearLayout.LayoutParams profileIconParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        profileIconParams.setMargins(0, 0, dp(12), 0);
        identity.addView(profileIcon, profileIconParams);

        LinearLayout labels = new LinearLayout(requireContext());
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(displayName(record), 16, true);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(title);
        long cachedSize = InstanceManager.getCachedDirectorySize(record.gameDirectory());
        String summary = instanceSummary(record, cachedSize);
        TextView subtitle = text(summary, 12, false);
        subtitle.setTextColor(0xFFC7D4DF);
        subtitle.setPadding(0, dp(3), 0, 0);
        labels.addView(subtitle);
        identity.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        card.addView(identity, inline ? new LinearLayout.LayoutParams(0, -2, 1)
                : new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(requireContext());
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, inline ? 0 : dp(10), 0, 0);
        if (selected) {
            TextView active = LauncherUi.label(requireContext(), getString(R.string.instance_active), 13, LauncherUi.MINT);
            active.setCompoundDrawablesRelative(LauncherUi.icon(requireContext(), R.drawable.bui_check, 16, LauncherUi.MINT), null, null, null);
            actions.addView(active);
        } else {
            Runnable select = () -> {
                InstanceManager.select(record.key);
                GamepadMapStore.invalidate();
                bindInstances();
            };
            card.setOnClickListener(v -> select.run());
            addAction(actions, R.string.instance_use, select);
        }
        addAction(actions, R.string.instance_more, () -> showActions(record));
        if (canDelete) {
            ImageButton delete = new ImageButton(requireContext());
            delete.setImageResource(R.drawable.ic_delete_compact);
            delete.setScaleType(android.widget.ImageView.ScaleType.CENTER);
            delete.setColorFilter(0xFFFF9A9A);
            delete.setBackgroundResource(R.drawable.bui_surface);
            delete.setContentDescription(getString(R.string.global_delete));
            delete.setPadding(0, 0, 0, 0);
            delete.setOnClickListener(v -> confirmDelete(record));
            LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(dp(36), dp(36));
            deleteParams.setMargins(dp(8), 0, 0, 0);
            actions.addView(delete, deleteParams);
        }
        card.addView(actions);
        if (selected || cover != null) {
            android.widget.FrameLayout banner = new android.widget.FrameLayout(requireContext());
            banner.setBackgroundResource(selected ? R.drawable.bui_selected : R.drawable.bui_surface);
            banner.setClipToOutline(true);
            ImageView landscape = new ImageView(requireContext());
            landscape.setScaleType(ImageView.ScaleType.CENTER_CROP);
            landscape.setAlpha(0.52f);
            banner.addView(landscape, new android.widget.FrameLayout.LayoutParams(-1, -1));
            InstanceCover.show(this, landscape, cover);
            card.setMinimumHeight(dp(selected ? 104 : 88));
            card.setBackgroundResource(R.drawable.bui_hero);
            banner.addView(card, new android.widget.FrameLayout.LayoutParams(-1, -2));
            mContainer.addView(banner, selected ? 0 : -1, params);
        } else {
            card.setBackgroundResource(R.drawable.bui_surface);
            mContainer.addView(card, params);
        }
        return subtitle;
    }

    private void loadInstanceSizes(List<InstanceManager.InstanceRecord> records,
                                   Map<String, TextView> labels, int generation) {
        PojavApplication.sExecutorService.execute(() -> {
            for (InstanceManager.InstanceRecord record : records) {
                if (!labels.containsKey(record.key)) continue;
                long size = InstanceManager.calculateDirectorySize(record.gameDirectory());
                Tools.runOnUiThread(() -> {
                    if (!isAdded() || generation != mLoadGeneration) return;
                    TextView label = labels.get(record.key);
                    if (label != null) {
                        label.setText(instanceSummary(record, size));
                    }
                });
            }
        });
    }

    private String instanceSummary(InstanceManager.InstanceRecord record, long sizeBytes) {
        String storage = sizeBytes >= 0L
                ? formatSize(sizeBytes)
                : getString(R.string.instance_storage_calculating);
        return firstNonEmpty(record.profile.lastVersionId, getString(R.string.launcher_version_unknown))
                + "  ·  " + storage;
    }

    private void showActions(InstanceManager.InstanceRecord record) {
        renderActionsPanel(record);
    }

    private void renderActionsPanel(InstanceManager.InstanceRecord record) {
        if (mContainer == null) return;
        mManagedKey = record.key;
        mCover.select(requireContext(), record.key);
        mLoadGeneration++;
        mContainer.removeAllViews();
        View root = requireView();
        root.scrollTo(0, 0);
        root.<TextView>findViewById(R.id.bui_instance_heading).setText(displayName(record));
        root.findViewById(R.id.bui_back_to_instances).setVisibility(View.VISIBLE);
        root.findViewById(R.id.bui_download_version).setVisibility(View.GONE);
        mImportButton.setVisibility(View.GONE);
        mStatus.setText(instanceSummary(record, InstanceManager.getCachedDirectorySize(record.gameDirectory())));

        String[] actions = getResources().getStringArray(R.array.instance_actions);
        GridLayout actionGrid = new GridLayout(requireContext());
        actionGrid.setAlignmentMode(GridLayout.ALIGN_MARGINS);
        actionGrid.setColumnCount(actionColumnCount());
        actionGrid.setUseDefaultMargins(false);
        mContainer.addView(actionGrid, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < actions.length; i++) {
            if (i == 11) continue;
            addActionCard(actionGrid, record, i, actions[i], actionDescription(i));
        }
        addActionCard(actionGrid, record, ACTION_HISTORY, getString(R.string.brp_title), getString(R.string.brp_desc));
        LauncherMotion.cards(actionGrid);
    }

    private void addActionCard(GridLayout grid, InstanceManager.InstanceRecord record,
                               int actionIndex, String title, String subtitle) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.START);
        card.setMinimumHeight(dp(105));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackgroundResource(R.drawable.bui_surface);
        LauncherMotion.press(card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> executeInstanceAction(record, actionIndex));

        ImageView icon = new ImageView(requireContext());
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setImageResource(actionIcon(actionIndex));
        card.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView titleView = text(title, 15, true);
        titleView.setPadding(0, dp(12), 0, 0);
        card.addView(titleView);
        if (Tools.isValidString(subtitle)) {
            TextView subtitleView = text(subtitle, 12, false);
            subtitleView.setTextColor(0xFFC7D4DF);
            subtitleView.setPadding(0, dp(4), 0, 0);
            card.addView(subtitleView);
        }

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = 0;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        params.setMargins(dp(5), dp(5), dp(5), dp(5));
        grid.addView(card, params);
    }

    private int actionColumnCount() {
        int widthDp = getResources().getConfiguration().screenWidthDp;
        return widthDp >= 720 ? 3 : 2;
    }

    private int actionIcon(int actionIndex) {
        switch (actionIndex) {
            case ACTION_HISTORY: return R.drawable.bui_history;
            case 0: return R.drawable.minecraft_chest;
            case 1: return R.drawable.minecraft_name_tag;
            case 2: return R.drawable.minecraft_book;
            case 3: return R.drawable.minecraft_nether_star;
            case 4: return R.drawable.minecraft_chiseled_bookshelf;
            case 5: return R.drawable.minecraft_bookshelf;
            case 6: return R.drawable.minecraft_grass_block;
            case 7: return R.drawable.minecraft_tnt;
            case 8: return R.drawable.minecraft_filled_map;
            case 9: return R.drawable.ic_battly_gamepad_line;
            case 10: return R.drawable.ic_folder;
            case 11: return R.drawable.ic_menu_delete_forever;
            default: return R.drawable.minecraft_chest;
        }
    }

    private String actionDescription(int actionIndex) {
        switch (actionIndex) {
            case 0: return getString(R.string.instance_action_duplicate_desc);
            case 1: return getString(R.string.instance_action_rename_desc);
            case 2: return getString(R.string.instance_action_export_desc);
            case 3: return getString(R.string.instance_action_update_desc);
            case 4: return getString(R.string.instance_action_snapshot_desc);
            case 5: return getString(R.string.instance_action_restore_desc);
            case 6: return getString(R.string.instance_action_worlds_desc);
            case 7: return getString(R.string.instance_action_crash_desc);
            case 8: return getString(R.string.instance_action_content_desc);
            case 9: return getString(R.string.instance_action_controller_desc);
            case 10: return getString(R.string.instance_action_open_desc);
            case 11: return getString(R.string.instance_action_delete_desc);
            default: return "";
        }
    }

    private void executeInstanceAction(InstanceManager.InstanceRecord record, int which) {
        switch (which) {
            case ACTION_HISTORY: showHistory(record); break;
            case 0: promptDuplicate(record); break;
            case 1: promptRename(record); break;
            case 2: mPendingExportKey = record.key; mExportInstance.launch(safeName(record.profile.name) + ".battly.zip"); break;
            case 3: checkModpackUpdate(record); break;
            case 4: createSnapshot(record); break;
            case 5: showSnapshots(record); break;
            case 6: showWorlds(record); break;
            case 7: showCrashDiagnosis(record); break;
            case 8: showContentProfiles(record); break;
            case 9: saveControllerProfile(record); break;
            case 10: Tools.openPath(requireContext(), record.gameDirectory(), false); break;
            case 11: confirmDelete(record); break;
        }
    }

    private void showHistory(InstanceManager.InstanceRecord record) {
        File game = record.gameDirectory();
        historyTask(() -> {
            boolean enabled = RestorePoints.isEnabled(game);
            List<RestorePoints.Point> points = RestorePoints.list(game);
            return () -> {
                Context context = requireContext();
                ScrollView scroll = new ScrollView(context);
                LinearLayout rows = new LinearLayout(context);
                rows.setOrientation(LinearLayout.VERTICAL);
                rows.setPadding(dp(20), dp(6), dp(20), dp(8));
                scroll.addView(rows);
                CheckBox toggle = new CheckBox(context);
                toggle.setChecked(enabled);
                toggle.setText(R.string.brp_enable);
                toggle.setTextColor(LauncherUi.MINT);
                rows.addView(toggle, -1, -2);
                TextView limits = text(getString(R.string.brp_limits, RestorePoints.MAX_POINTS,
                        RestorePoints.HISTORY_MIB, RestorePoints.MAX_FILES, RestorePoints.POINT_MIB), 13, false);
                limits.setTextColor(LauncherUi.MUTED);
                limits.setPadding(0, dp(4), 0, dp(12));
                rows.addView(limits);
                if (points.isEmpty()) rows.addView(text(getString(R.string.brp_empty), 14, false));
                AlertDialog dialog = Tools.showStyledDialog(Tools.createStyledDialogBuilder(context)
                        .setTitle(R.string.brp_title).setView(scroll).setNegativeButton(android.R.string.cancel, null));
                toggle.setOnCheckedChangeListener((button, checked) -> {
                    dialog.dismiss();
                    historyTask(() -> {
                        RestorePoints.setEnabled(game, checked);
                        return () -> showHistory(record);
                    });
                });
                for (RestorePoints.Point point : points) {
                    String date = DateFormat.getDateTimeInstance().format(new Date(point.created));
                    TextView row = LauncherUi.label(context, point.label + "\n"
                            + getString(R.string.brp_row, date, point.count(), formatSize(point.bytes)), 14, 0xffffffff);
                    row.setMaxLines(4);
                    row.setBackgroundResource(R.drawable.bui_surface);
                    row.setPadding(dp(12), dp(10), dp(12), dp(10));
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
                    params.bottomMargin = dp(6);
                    rows.addView(row, params);
                    LauncherMotion.press(row);
                    row.setOnClickListener(v -> {
                        dialog.dismiss();
                        historyTask(() -> {
                            RestorePoints.Preview plan = RestorePoints.preview(game, point);
                            return () -> confirmHistory(record, game, plan);
                        });
                    });
                }
            };
        });
    }

    private void confirmHistory(InstanceManager.InstanceRecord record, File game, RestorePoints.Preview plan) {
        if (plan.recover.isEmpty() && plan.remove.isEmpty()) {
            Toast.makeText(requireContext(), R.string.brp_unchanged, Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder message = new StringBuilder(getString(R.string.brp_confirm, displayName(record)));
        for (String path : plan.recover) message.append("\n\n").append(getString(R.string.brp_recover, path));
        for (String path : plan.remove) message.append("\n\n").append(getString(R.string.brp_remove, path));
        String backup = getString(R.string.brp_backup);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.brp_restore).setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.brp_restore, (d, w) -> historyTask(() -> {
                    RestorePoints.restore(game, plan, backup);
                    InstanceManager.invalidateDirectorySize(game);
                    return () -> {
                        Toast.makeText(requireContext(), R.string.brp_success, Toast.LENGTH_SHORT).show();
                        bindInstances(record.key);
                    };
                })));
    }

    private void historyTask(Callable<Runnable> task) {
        int generation = mLoadGeneration;
        AlertDialog loading = Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setMessage(R.string.global_wait).setCancelable(false));
        PojavApplication.sExecutorService.execute(() -> {
            Runnable result;
            try {
                result = task.call();
            } catch (Exception failure) {
                result = () -> Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                        .setTitle(R.string.brp_title).setMessage(R.string.brp_failure)
                        .setPositiveButton(android.R.string.ok, null));
            }
            Runnable finish = result;
            Tools.runOnUiThread(() -> {
                if (loading.isShowing()) loading.dismiss();
                if (isAdded() && generation == mLoadGeneration) finish.run();
            });
        });
    }

    private void showContentProfiles(InstanceManager.InstanceRecord record) {
        List<File> profiles = ContentProfileManager.list(record.profile);
        String[] labels = new String[profiles.size() + 1];
        labels[0] = getString(R.string.content_profile_save);
        for (int i = 0; i < profiles.size(); i++) labels[i + 1] = profiles.get(i).getName().replaceFirst("\\.json$", "");
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.content_profiles_title)
                .setItems(labels, (d, which) -> {
                    if (which == 0) promptSaveContentProfile(record);
                    else runTask(() -> {
                        InstanceManager.createSnapshot(record.key, "before-content-profile");
                        ContentProfileManager.apply(record.profile, profiles.get(which - 1));
                        return profiles.get(which - 1).getName();
                    }, R.string.content_profile_applied);
                }));
    }

    private void promptSaveContentProfile(InstanceManager.InstanceRecord record) {
        EditText input = new EditText(requireContext());
        input.setSingleLine();
        input.setHint(R.string.content_profile_name);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.content_profile_save)
                .setView(LauncherUi.dialogField(input))
                .setPositiveButton(android.R.string.ok, (d, w) -> runTask(() ->
                        ContentProfileManager.save(record.profile, input.getText().toString()).getName(), R.string.content_profile_saved))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void checkModpackUpdate(InstanceManager.InstanceRecord record) {
        Toast.makeText(requireContext(), R.string.global_wait, Toast.LENGTH_SHORT).show();
        PojavApplication.sExecutorService.execute(() -> {
            try {
                ModpackLifecycleManager.UpdateInfo update = ModpackLifecycleManager.check(requireContext(), record.profile);
                Tools.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    if (!update.managed) {
                        Toast.makeText(requireContext(), R.string.modpack_not_managed, Toast.LENGTH_LONG).show();
                    } else if (!update.available) {
                        Toast.makeText(requireContext(), R.string.modpack_up_to_date, Toast.LENGTH_LONG).show();
                    } else {
                        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                                .setTitle(R.string.modpack_check_update)
                                .setMessage(getString(R.string.modpack_update_available, update.versionName))
                                .setPositiveButton(R.string.modpack_update_install, (d, w) -> runTask(() ->
                                        ModpackLifecycleManager.update(requireContext(), record.key, update), R.string.modpack_updated))
                                .setNegativeButton(android.R.string.cancel, null));
                    }
                });
            } catch (Throwable throwable) {
                Tools.runOnUiThread(() -> { if (isAdded()) Tools.showError(requireContext(), throwable); });
            }
        });
    }

    private void promptDuplicate(InstanceManager.InstanceRecord record) {
        EditText input = new EditText(requireContext());
        input.setSingleLine();
        String sourceName = firstNonEmpty(record.profile.name, getString(R.string.instance_default_name));
        input.setText(getString(R.string.instance_copy_name, sourceName));
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.instance_duplicate)
                .setView(LauncherUi.dialogField(input))
                .setPositiveButton(android.R.string.ok, (d, w) -> runTask(() ->
                        InstanceManager.duplicate(record.key, input.getText().toString()), R.string.instance_duplicated))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void promptRename(InstanceManager.InstanceRecord record) {
        EditText input = new EditText(requireContext());
        input.setSingleLine();
        input.setText(record.profile.name);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.instance_rename)
                .setView(LauncherUi.dialogField(input))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    InstanceManager.rename(record.key, input.getText().toString());
                    bindInstances();
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void createSnapshot(InstanceManager.InstanceRecord record) {
        runTask(() -> InstanceManager.createSnapshot(record.key, "manual").getAbsolutePath(), R.string.instance_snapshot_created);
    }

    private void showSnapshots(InstanceManager.InstanceRecord record) {
        List<File> snapshots = InstanceManager.snapshots(record.key);
        if (snapshots.isEmpty()) {
            Toast.makeText(requireContext(), R.string.instance_no_snapshots, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[snapshots.size()];
        for (int i = 0; i < snapshots.size(); i++) names[i] = DateFormat.getDateTimeInstance().format(new Date(snapshots.get(i).lastModified()));
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.instance_restore_snapshot)
                .setItems(names, (d, which) -> runTask(() -> {
                    InstanceManager.rollback(record.key, snapshots.get(which));
                    return record.key;
                }, R.string.instance_snapshot_restored)));
    }

    private void showWorlds(InstanceManager.InstanceRecord record) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AlertDialog loading = Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.world_manager_title)
                .setMessage(R.string.world_manager_loading));
        loading.setCanceledOnTouchOutside(false);
        loading.setOnCancelListener(dialog -> cancelled.set(true));
        PojavApplication.sExecutorService.execute(() -> {
            List<WorldManager.WorldInfo> worlds = WorldManager.list(record.profile);
            Tools.runOnUiThread(() -> {
                if (loading.isShowing()) loading.dismiss();
                if (!isAdded() || cancelled.get()) return;
                showWorldList(record, worlds);
            });
        });
    }

    private void showWorldList(InstanceManager.InstanceRecord record, List<WorldManager.WorldInfo> worlds) {
        String[] labels = new String[worlds.size() + 1];
        labels[0] = getString(R.string.world_import);
        for (int i = 0; i < worlds.size(); i++) {
            WorldManager.WorldInfo world = worlds.get(i);
            labels[i + 1] = world.displayName + "  ·  " + formatSize(world.sizeBytes);
        }
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.world_manager_title)
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        mPendingWorldProfileKey = record.key;
                        mImportWorld.launch("application/zip");
                    } else showWorldActions(record, worlds.get(which - 1));
                }));
    }

    private void showWorldActions(InstanceManager.InstanceRecord record, WorldManager.WorldInfo world) {
        String[] labels = {getString(R.string.world_export), getString(R.string.world_duplicate),
                getString(R.string.global_delete), getString(R.string.global_open)};
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(world.displayName)
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        mPendingWorldExport = world;
                        mExportWorld.launch(safeName(world.displayName) + ".zip");
                    } else if (which == 1) {
                        runTask(() -> WorldManager.duplicate(world, record.profile, world.displayName + " copy").getName(), R.string.world_duplicated);
                    } else if (which == 2) {
                        runTask(() -> { WorldManager.delete(world); return world.displayName; }, R.string.world_deleted);
                    } else {
                        Tools.openPath(requireContext(), world.directory, false);
                    }
                }));
    }

    private void showCrashDiagnosis(InstanceManager.InstanceRecord record) {
        View owner = getView();
        int request = ++diagnosisRequest;
        Toast.makeText(requireContext(), R.string.global_wait, Toast.LENGTH_SHORT).show();
        PojavApplication.sExecutorService.execute(() -> {
            try {
                CrashAnalysisEngine.Report report = CrashAnalysisEngine.analyze(record.profile, -1, null);
                Tools.runOnUiThread(() -> {
                    if (request == diagnosisRequest && isResumed() && owner == getView()) {
                        showDiagnosisResult(record, report);
                    }
                });
            } catch (RuntimeException error) {
                Tools.runOnUiThread(() -> {
                    if (request == diagnosisRequest && isResumed() && owner == getView()) {
                        Tools.showError(requireContext(), error);
                    }
                });
            }
        });
    }

    private void showDiagnosisResult(InstanceManager.InstanceRecord record, CrashAnalysisEngine.Report report) {
        if (report.findings.isEmpty()) {
            Toast.makeText(requireContext(), R.string.crash_no_findings, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[report.findings.size()];
        for (int i = 0; i < labels.length; i++) {
            CrashAnalysisEngine.Finding finding = report.findings.get(i);
            labels[i] = finding.title + "\n" + finding.recommendation;
        }
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.crash_diagnosis_title)
                .setItems(labels, (d, which) -> {
                    CrashAnalysisEngine.Finding finding = report.findings.get(which);
                    if (finding.action == CrashAnalysisEngine.Action.OPEN_LOG) {
                        Tools.swapFragment(requireActivity(), LogViewerFragment.class, LogViewerFragment.TAG, null);
                        return;
                    }
                    if (!CrashAnalysisEngine.canApplyRecovery(finding)) {
                        Toast.makeText(requireContext(), R.string.crash_recovery_manual, Toast.LENGTH_LONG).show();
                        return;
                    }
                    String manual = getString(R.string.crash_recovery_manual);
                    runTask(() -> {
                        boolean changed = CrashAnalysisEngine.applyRecovery(record.profile, finding);
                        if (!changed) throw new java.io.IOException(manual);
                        LauncherProfiles.write();
                        return record.key;
                    }, R.string.crash_recovery_applied);
                }));
    }

    private void saveControllerProfile(InstanceManager.InstanceRecord record) {
        runTask(() -> {
            ControllerProfileManager.save(record.profile);
            return record.key;
        }, R.string.controller_profile_saved);
    }

    private void confirmDelete(InstanceManager.InstanceRecord record) {
        File cover = InstanceCover.file(requireContext(), record.key);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.global_delete)
                .setMessage(R.string.instance_delete_confirm)
                .setPositiveButton(R.string.global_delete, (d, w) -> runTask(() -> {
                    InstanceManager.delete(record.key, true);
                    cover.delete();
                    return record.key;
                }, R.string.instance_deleted))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void importInstance(Uri uri) {
        if (uri == null) return;
        runTask(() -> {
            try (InputStream input = requireContext().getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("Unable to open archive");
                return InstanceManager.importInstance(input, "Imported instance");
            }
        }, R.string.instance_imported);
    }

    private void exportInstance(Uri uri) {
        String key = mPendingExportKey;
        mPendingExportKey = null;
        if (uri == null || key == null) return;
        runTask(() -> {
            try (OutputStream output = requireContext().getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("Unable to create archive");
                InstanceManager.exportInstance(key, output);
                return key;
            }
        }, R.string.instance_exported);
    }

    private void importWorld(Uri uri) {
        String key = mPendingWorldProfileKey;
        mPendingWorldProfileKey = null;
        if (uri == null || key == null) return;
        MinecraftProfile profile = profile(key);
        runTask(() -> {
            try (InputStream input = requireContext().getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IllegalStateException("Unable to open world");
                return WorldManager.importWorld(profile, input, "Imported world").getName();
            }
        }, R.string.world_imported);
    }

    private void exportWorld(Uri uri) {
        WorldManager.WorldInfo world = mPendingWorldExport;
        mPendingWorldExport = null;
        if (uri == null || world == null) return;
        runTask(() -> {
            try (OutputStream output = requireContext().getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IllegalStateException("Unable to create world archive");
                WorldManager.exportWorld(world, output);
                return world.displayName;
            }
        }, R.string.world_exported);
    }

    private MinecraftProfile profile(String key) {
        LauncherProfiles.load();
        return LauncherProfiles.mainProfileJson.profiles.get(key);
    }

    private void runTask(Task task, int successMessage) {
        Toast.makeText(requireContext(), R.string.global_wait, Toast.LENGTH_SHORT).show();
        PojavApplication.sExecutorService.execute(() -> {
            try {
                task.run();
                Tools.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(), successMessage, Toast.LENGTH_SHORT).show();
                    bindInstances();
                });
            } catch (Throwable throwable) {
                Tools.runOnUiThread(() -> { if (isAdded()) Tools.showError(requireContext(), throwable); });
            }
        });
    }

    private void addAction(LinearLayout parent, int text, Runnable action) {
        Button button = new Button(requireContext());
        button.setText(text);
        boolean primary = text == R.string.instance_use;
        button.setAllCaps(false);
        button.setPadding(dp(12), 0, dp(12), 0);
        button.setTextColor(primary ? 0xff0b2021 : LauncherUi.MINT);
        button.setTextSize(13);
        button.setBackgroundResource(primary ? R.drawable.bui_play : R.drawable.bui_surface);
        LauncherMotion.press(button);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(42));
        params.setMargins(dp(8), 0, 0, 0);
        parent.addView(button, params);
    }

    private TextView text(String value, int size, boolean bold) {
        TextView text = new TextView(requireContext());
        text.setText(value);
        text.setTextColor(0xFFFFFFFF);
        text.setTextSize(size);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return text;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private static String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L * 1024L) return String.format(java.util.Locale.US, "%.1f GB", bytes / 1073741824d);
        if (bytes >= 1024L * 1024L) return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576d);
        return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024d);
    }

    private static String firstNonEmpty(String... values) {
        for (String value : values) if (Tools.isValidString(value)) return value;
        return "";
    }

    private static String safeName(String value) {
        String safe = value == null ? "instance" : value.replaceAll("[^A-Za-z0-9._-]+", "-");
        return safe.isEmpty() ? "instance" : safe;
    }

    private interface Task { Object run() throws Exception; }
}
