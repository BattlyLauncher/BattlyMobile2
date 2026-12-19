package net.kdt.pojavlaunch.fragments;

import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.InstanceSummary;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceImport;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceWorldTarget;
import net.kdt.pojavlaunch.utils.WorldManager;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.utils.ContentDependencyAnalyzer;
import net.kdt.pojavlaunch.utils.InstalledContentIconLoader;
import net.kdt.pojavlaunch.utils.LibraryContentRules;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class LibraryCenterFragment extends Fragment {
    public static final String TAG = "LibraryCenterFragment";
    private static final String STATE_SELECTED_PROFILE_KEY = "selected_profile_key";
    private static final String STATE_IMPORT_TARGET = "workspace_import_target";
    private static final Pattern JSON_NAME = Pattern.compile("\"(?:name|modid|id|title)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern JSON_VERSION = Pattern.compile("\"(?:version|mod_version)\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TOML_NAME = Pattern.compile("displayName\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern TOML_VERSION = Pattern.compile("version\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern TOML_ICON = Pattern.compile("logoFile\\s*=\\s*\"([^\"]+)\"");
    private LinearLayout mInstalledContentContainer;
    private TextView mInstanceSelector;
    private static final int[] LABELS = {R.string.bui_modpacks, R.string.library_installed_mods, R.string.bui_textures,
            R.string.library_installed_shaders, R.string.library_installed_datapacks, R.string.world_manager_title};
    private static final int[] ART = {R.drawable.minecraft_chest, R.drawable.minecraft_diamond_pickaxe,
            R.drawable.minecraft_chiseled_bookshelf, R.drawable.minecraft_nether_star, R.drawable.minecraft_grass_block,
            R.drawable.minecraft_book};
    private int contentType = SearchFilters.TYPE_MOD;
    private boolean installed;
    private final Set<String> installedNames = new HashSet<>();
    private MinecraftProfile mSelectedProfile;
    private String mSelectedProfileKey;
    private Bundle mImportTarget;
    private WorkspaceImportModel mImports;
    private AlertDialog mImportDialog;
    private WorkspaceModUpdateDialog mUpdates;
    private int mInstalledContentRequestId;
    private final ActivityResultLauncher<String[]> mDocumentPicker = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), this::onDocumentsPicked);

    public LibraryCenterFragment() {
        super(R.layout.fragment_library_center);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mInstalledContentContainer = view.findViewById(R.id.library_installed_content_container);
        mInstanceSelector = view.findViewById(R.id.library_instance_selector);
        mImports = new ViewModelProvider(this).get(WorkspaceImportModel.class);
        String selection = savedInstanceState == null ? mSelectedProfileKey
                : savedInstanceState.getString(STATE_SELECTED_PROFILE_KEY);
        mSelectedProfile = null;
        selectProfile(selection);
        if (mSelectedProfile == null) selectInitialProfile();
        if (savedInstanceState != null) {
            mImportTarget = savedInstanceState.getBundle(STATE_IMPORT_TARGET);
            contentType = savedInstanceState.getInt("section", SearchFilters.TYPE_MOD);
            installed = savedInstanceState.getBoolean("installed");
        }
        mInstanceSelector.setOnClickListener(v -> showInstanceSelector());
        com.bumptech.glide.Glide.with(this).load(R.drawable.battly_valley)
                .into((ImageView) view.findViewById(R.id.bui_instance_image));
        LinearLayout sidebar = view.findViewById(R.id.bui_sidebar);
        for (int type : new int[]{SearchFilters.TYPE_MOD, SearchFilters.TYPE_MODPACK, SearchFilters.TYPE_SHADER,
                SearchFilters.TYPE_RESOURCEPACK, SearchFilters.TYPE_WORLD, SearchFilters.TYPE_DATAPACK}) {
            TextView tab = LauncherUi.rail(sidebar, LABELS[type], ART[type], true);
            tab.setTag(type);
            tab.setOnClickListener(v -> {
                if (contentType == type) return;
                contentType = type;
                installed = false;
                displaySection();
                net.kdt.pojavlaunch.utils.LauncherMotion.section(view.findViewById(R.id.bui_content));
            });
        }
        LauncherUi.rail(sidebar, R.string.bui_files, R.drawable.bui_folder_open, false).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), BattlyFileManagerFragment.class, BattlyFileManagerFragment.TAG,
                        BattlyFileManagerFragment.createArguments(new File(Tools.DIR_GAME_HOME))));
        LauncherUi.rail(sidebar, R.string.bui_appearance, R.drawable.bui_shirt, false).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), BattlySkinManagerFragment.class, BattlySkinManagerFragment.TAG, null));
        TextView action = view.findViewById(R.id.bui_import);
        action.setOnClickListener(v -> openImportPicker());
        action.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL) updateImportLabel(action);
        });
        mImports.phase.observe(getViewLifecycleOwner(), this::showImportState);
        view.findViewById(R.id.bui_browse).setOnClickListener(v -> showLibrary(false));
        view.findViewById(R.id.bui_installed).setOnClickListener(v -> {
            if (contentType == SearchFilters.TYPE_MODPACK) {
                Tools.swapFragment(requireActivity(), InstanceManagerFragment.class, InstanceManagerFragment.TAG, null);
            } else showLibrary(true);
        });
        displaySection();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("section", contentType);
        outState.putBoolean("installed", installed);
        outState.putString(STATE_SELECTED_PROFILE_KEY, mSelectedProfileKey);
        outState.putBundle(STATE_IMPORT_TARGET, mImportTarget);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (mInstalledContentContainer != null) {
            bindInstalledContent();
        }
    }

    private void displaySection() {
        View view = requireView();
        LinearLayout sidebar = view.findViewById(R.id.bui_sidebar);
        for (int i = 1; i < sidebar.getChildCount(); i++) {
            TextView tab = (TextView) sidebar.getChildAt(i);
            LauncherUi.mark(tab, Integer.valueOf(contentType).equals(tab.getTag()));
        }
        ((TextView) view.findViewById(R.id.bui_heading)).setText(LABELS[contentType]);
        updateImportLabel(view.findViewById(R.id.bui_import));
        ((TextView) view.findViewById(R.id.bui_installed)).setText(R.string.bui_installed);
        installedNames.clear();
        Bundle args = SearchModFragment.createArguments(contentType);
        args.putString(SearchModFragment.PROFILE, mSelectedProfileKey);
        androidx.fragment.app.FragmentManager manager = getChildFragmentManager();
        androidx.fragment.app.Fragment existing = manager.findFragmentById(R.id.bui_content);
        if (!manager.isStateSaved() && (existing == null || !existing.requireArguments().keySet().containsAll(args.keySet())
                || existing.requireArguments().getInt(SearchModFragment.ARG_CONTENT_TYPE) != contentType
                || !android.text.TextUtils.equals(existing.requireArguments().getString(SearchModFragment.PROFILE), mSelectedProfileKey))) {
            manager.beginTransaction().replace(R.id.bui_content, SearchModFragment.class, args).commit();
        }
        showLibrary(installed);
        if (!installed && isResumed()) bindInstalledContent();
    }

    private void showLibrary(boolean show) {
        boolean changed = installed != show;
        installed = show;
        View view = requireView();
        LauncherUi.mark(view.findViewById(R.id.bui_browse), !show);
        LauncherUi.mark(view.findViewById(R.id.bui_installed), show);
        view.findViewById(R.id.bui_content).setVisibility(show ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.bui_library).setVisibility(show ? View.VISIBLE : View.GONE);
        if (show && isResumed()) bindInstalledContent();
        if (changed) net.kdt.pojavlaunch.utils.LauncherMotion.section(
                view.findViewById(show ? R.id.bui_library : R.id.bui_content));
    }

    boolean isInstalled(String title) {
        return title != null && installedNames.contains(title.trim().toLowerCase(Locale.ROOT));
    }

    @Override public void onDestroyView() {
        mInstalledContentRequestId++;
        if (mUpdates != null) {
            mUpdates.close();
            mUpdates = null;
        }
        if (mImportDialog != null) {
            mImportDialog.dismiss();
            mImportDialog = null;
        }
        mInstalledContentContainer = null;
        mInstanceSelector = null;
        super.onDestroyView();
    }

    private void updateImportLabel(TextView action) {
        String label = getString(importLabel(contentType));
        action.setContentDescription(label);
        int width = action.getWidth() - action.getCompoundPaddingLeft() - action.getCompoundPaddingRight();
        if (width > 0 && action.getPaint().measureText(label) > width) {
            label = getString(R.string.instance_import);
            if (action.getPaint().measureText(label) > width) label = "";
        }
        if (!label.contentEquals(action.getText())) action.setText(label);
    }

    private static int importLabel(int type) {
        switch (type) {
            case SearchFilters.TYPE_MOD: return R.string.bui_import;
            case SearchFilters.TYPE_RESOURCEPACK: return R.string.workspace_import_textures;
            case SearchFilters.TYPE_SHADER: return R.string.workspace_import_shaders;
            case SearchFilters.TYPE_DATAPACK: return R.string.workspace_import_datapacks;
            case SearchFilters.TYPE_WORLD: return R.string.workspace_import_worlds;
            default: return R.string.instance_import;
        }
    }

    private void openImportPicker() {
        if (mImportTarget != null || mImports.phase.getValue() != WorkspaceImportModel.Phase.IDLE) return;
        if (contentType == SearchFilters.TYPE_MODPACK) {
            try {
                ((LauncherActivity) requireActivity()).modpackImportLauncher.launch(null);
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(requireContext(), R.string.workspace_import_picker_error, Toast.LENGTH_LONG).show();
            }
            return;
        }
        if (mSelectedProfile == null || !Tools.isValidString(mSelectedProfileKey)) {
            Toast.makeText(requireContext(), R.string.workspace_import_instance_missing, Toast.LENGTH_LONG).show();
            return;
        }
        Bundle target = WorkspaceImportModel.target(mSelectedProfileKey, mSelectedProfile,
                profileLabel(mSelectedProfile), contentType);
        if (contentType == SearchFilters.TYPE_DATAPACK) mImports.findWorlds(target);
        else launchImportPicker(target);
    }

    private void launchImportPicker(@NonNull Bundle target) {
        try {
            mImportTarget = target;
            // Providers often use application/octet-stream for both JAR and ZIP files.
            mDocumentPicker.launch(new String[]{"*/*"});
        } catch (ActivityNotFoundException | SecurityException e) {
            mImportTarget = null;
            Toast.makeText(requireContext(), R.string.workspace_import_picker_error, Toast.LENGTH_LONG).show();
        }
    }

    private void onDocumentsPicked(List<Uri> uris) {
        Bundle target = mImportTarget;
        mImportTarget = null;
        if (uris == null || uris.isEmpty() || !isAdded()) return;
        if (target == null) {
            Toast.makeText(requireContext(), R.string.workspace_import_instance_missing, Toast.LENGTH_LONG).show();
            return;
        }
        target.setClassLoader(WorkspaceImportModel.class.getClassLoader());
        mImports.start(requireContext().getApplicationContext().getContentResolver(), target, uris);
    }

    private void showImportState(WorkspaceImportModel.Phase phase) {
        View view = requireView();
        boolean busy = phase != WorkspaceImportModel.Phase.IDLE;
        View action = view.findViewById(R.id.bui_import);
        action.setEnabled(!busy);
        action.setAlpha(busy ? 0.55f : 1f);
        view.findViewById(R.id.workspace_import_progress).setVisibility(
                phase == WorkspaceImportModel.Phase.WORKING ? View.VISIBLE : View.GONE);
        if (phase == WorkspaceImportModel.Phase.CHOOSE_WORLD) {
            showWorldTargets();
        } else if (phase == WorkspaceImportModel.Phase.CONFIRM) {
            showReplacementDialog();
        } else if (phase == WorkspaceImportModel.Phase.FINISHED) {
            String message;
            if (mImports.missingInstance) {
                message = getString(R.string.workspace_import_instance_missing);
            } else if (mImports.missingWorld && mImports.imported == 0) {
                message = getString(R.string.workspace_world_target_unavailable);
            } else if (mImports.imported == 0 && mImports.ioError) {
                message = getString(R.string.workspace_import_error, mImports.label);
            } else if (mImports.imported == 0) {
                message = getString(importFailure(mImports.type));
            } else {
                message = mImports.skipped == 0
                        ? getString(R.string.workspace_import_success, mImports.imported, mImports.label)
                        : getString(R.string.workspace_import_partial, mImports.imported, mImports.label, mImports.skipped);
                bindInstalledContent();
            }
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            mImports.reset();
        }
    }

    private static int importFailure(int type) {
        switch (type) {
            case SearchFilters.TYPE_RESOURCEPACK: return R.string.workspace_import_invalid_textures;
            case SearchFilters.TYPE_SHADER: return R.string.workspace_import_invalid_shaders;
            case SearchFilters.TYPE_DATAPACK: return R.string.workspace_import_invalid_datapacks;
            case SearchFilters.TYPE_WORLD: return R.string.workspace_import_invalid_worlds;
            default: return R.string.library_import_mods_invalid;
        }
    }

    private void showWorldTargets() {
        if (mImports.worldLabels.isEmpty()) {
            selectDatapackTarget(0);
            return;
        }
        if (mImportDialog != null && mImportDialog.isShowing()) return;
        String[] labels = new String[mImports.worldLabels.size() + 1];
        labels[0] = getString(R.string.workspace_world_target_general);
        for (int i = 1; i < labels.length; i++) labels[i] = mImports.worldLabels.get(i - 1);
        mImportDialog = Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.workspace_world_target_title)
                .setItems(labels, (d, which) -> selectDatapackTarget(which))
                .setNegativeButton(android.R.string.cancel, (d, which) -> mImports.reset())
                .setOnCancelListener(d -> mImports.reset()));
    }

    private void selectDatapackTarget(int which) {
        if (mImports.phase.getValue() != WorkspaceImportModel.Phase.CHOOSE_WORLD || getView() == null) return;
        launchImportPicker(mImports.chooseWorld(which));
    }

    private void showReplacementDialog() {
        if (mImportDialog != null && mImportDialog.isShowing()) return;
        ContentResolver resolver = requireContext().getApplicationContext().getContentResolver();
        AlertDialog.Builder builder = Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.workspace_import_replace_title)
                .setMessage(getString(R.string.workspace_import_replace_message, mImports.label,
                        android.text.TextUtils.join("\n", mImports.replacements)))
                .setPositiveButton(R.string.workspace_import_replace, (d, w) -> mImports.confirm(resolver, true))
                .setNegativeButton(android.R.string.cancel, (d, w) -> mImports.reset())
                .setOnCancelListener(d -> mImports.reset());
        if (mImports.hasNewFiles()) {
            builder.setNeutralButton(R.string.workspace_import_skip, (d, w) -> mImports.confirm(resolver, false));
        }
        mImportDialog = Tools.showStyledDialog(builder);
    }

    private void bindInstalledContent() {
        if (mInstalledContentContainer == null) return;
        mInstalledContentContainer.removeAllViews();
        int requestId = ++mInstalledContentRequestId;
        if (contentType == SearchFilters.TYPE_MODPACK) return;
        if (mSelectedProfile == null) selectInitialProfile();
        if (mSelectedProfile == null) return;
        int title = contentType == SearchFilters.TYPE_RESOURCEPACK ? R.string.library_installed_resourcepacks : LABELS[contentType];
        File directory = getSectionDirectory(mSelectedProfile, title);
        PojavApplication.sExecutorService.execute(() -> {
            InstalledSection section = scanInstalledSection(title, directory);
            List<InstalledSection> saves = new ArrayList<>();
            if (title == R.string.library_installed_datapacks) {
                try {
                    for (WorkspaceWorldTarget target : WorkspaceWorldTarget.list(directory.getParentFile())) {
                        File packs = WorkspaceImport.directory(target.world, SearchFilters.TYPE_DATAPACK);
                        if (!packs.isDirectory()) continue;
                        InstalledSection local = scanInstalledSection(title, packs);
                        if (local.fileCount == 0) continue;
                        local.worldLabel = target.label(WorldManager.displayName(target.world));
                        saves.add(local);
                    }
                } catch (IOException e) {
                    android.util.Log.w(TAG, "Cannot list world datapacks", e);
                }
            }
            Tools.runOnUiThread(() -> {
                if (getView() == null || requestId != mInstalledContentRequestId) return;
                installedNames.clear();
                // A pack in one save is not installed for the entire instance.
                for (ContentInfo info : section.entries) {
                    if (info.enabled && info.name != null) installedNames.add(info.name.trim().toLowerCase(Locale.ROOT));
                }
                int count = section.fileCount;
                for (InstalledSection save : saves) count += save.fileCount;
                ((TextView) requireView().findViewById(R.id.bui_installed))
                        .setText(getString(R.string.bui_installed) + "  " + count);
                if (installed) {
                    if (saves.isEmpty() || section.fileCount > 0) addInstalledSection(section);
                    for (InstalledSection save : saves) addInstalledSection(save);
                }
                androidx.fragment.app.Fragment child = getChildFragmentManager().findFragmentById(R.id.bui_content);
                if (child instanceof SearchModFragment) ((SearchModFragment) child).refreshInstalled();
            });
        });
    }

    private InstalledSection scanInstalledSection(int titleRes, File directory) {
        File[] files = directory.exists()
                ? directory.listFiles(file -> !file.getName().startsWith(".") && (file.isFile() || file.isDirectory()))
                : null;
        if (files == null) {
            files = new File[0];
        }
        Arrays.sort(files, Comparator.comparing(file -> file.getName().toLowerCase()));
        List<ContentInfo> entries = new ArrayList<>();
        for (File file : files) {
            entries.add(readContentInfo(titleRes, file));
        }
        long totalBytes = 0L;
        int folders = 0;
        for (File file : files) {
            if (file.isDirectory()) {
                folders++;
            }
            totalBytes += getSize(file);
        }
        return new InstalledSection(titleRes, directory, files.length, folders, totalBytes, entries);
    }

    private void addInstalledSection(InstalledSection section) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_battly_form_panel);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(cardParams);

        LinearLayout header = new LinearLayout(requireContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        TextView title = new TextView(requireContext());
        if (section.worldLabel != null) title.setText(section.worldLabel);
        else title.setText(section.titleRes == R.string.library_installed_datapacks
                ? R.string.workspace_world_target_general : section.titleRes);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView count = new TextView(requireContext());
        count.setText(getResources().getQuantityString(R.plurals.library_installed_count, section.fileCount, section.fileCount));
        count.setTextColor(0xFFC7D4DF);
        count.setTextSize(12);
        header.addView(count);
        if (section.titleRes == R.string.library_installed_mods && section.fileCount > 0) {
            Button analyze = actionButton(R.string.library_analyze_mods, android.R.drawable.ic_menu_info_details,
                    v -> analyzeMods(section.directory));
            LinearLayout.LayoutParams analyzeParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
            analyzeParams.setMargins(dp(8), 0, 0, 0);
            header.addView(analyze, analyzeParams);
        }
        header.setClickable(true);
        header.setFocusable(true);
        header.setOnClickListener(v -> Tools.openPath(requireContext(), section.directory, false));
        card.addView(header);

        TextView detail = new TextView(requireContext());
        detail.setText(buildInstalledDetail(section));
        detail.setTextColor(0xFF93AEBB);
        detail.setTextSize(12);
        detail.setPadding(0, dp(8), 0, 0);
        card.addView(detail);

        if (section.titleRes == R.string.library_installed_mods && section.fileCount > 0) {
            Button updates = actionButton(R.string.workspace_updates_check, android.R.drawable.ic_popup_sync, v -> {
                mUpdates = new WorkspaceModUpdateDialog(requireContext(), mSelectedProfileKey,
                        mSelectedProfile, section.directory, this::bindInstalledContent);
                mUpdates.check();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.topMargin = dp(8);
            updates.setMinimumHeight(dp(44));
            card.addView(updates, params);
        }

        if (section.entries.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.library_installed_empty);
            empty.setTextColor(0xFFC7D4DF);
            empty.setTextSize(12);
            empty.setPadding(0, dp(10), 0, 0);
            card.addView(empty);
        } else {
            addPaginatedContentRows(card, section);
        }

        mInstalledContentContainer.addView(card);
    }

    private void addPaginatedContentRows(LinearLayout card, InstalledSection section) {
        LinearLayout rows = new LinearLayout(requireContext());
        rows.setOrientation(LinearLayout.VERTICAL);
        card.addView(rows);

        int[] visibleCount = {LibraryContentRules.nextVisibleCount(0, section.entries.size())};
        appendContentRows(rows, section.entries, 0, visibleCount[0]);
        if (visibleCount[0] >= section.entries.size()) return;

        Button showMore = new Button(requireContext());
        showMore.setAllCaps(false);
        showMore.setTextColor(0xFF8DEEDC);
        showMore.setTextSize(12);
        showMore.setTypeface(Typeface.DEFAULT_BOLD);
        showMore.setBackgroundResource(R.drawable.bg_battly_button_secondary);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        params.setMargins(0, dp(10), 0, 0);
        showMore.setLayoutParams(params);
        updateShowMoreButton(showMore, visibleCount[0], section.entries.size());
        showMore.setOnClickListener(v -> {
            int previousCount = visibleCount[0];
            visibleCount[0] = LibraryContentRules.nextVisibleCount(previousCount, section.entries.size());
            appendContentRows(rows, section.entries, previousCount, visibleCount[0]);
            if (visibleCount[0] >= section.entries.size()) {
                showMore.setVisibility(View.GONE);
            } else {
                updateShowMoreButton(showMore, visibleCount[0], section.entries.size());
            }
        });
        card.addView(showMore);
    }

    private void appendContentRows(LinearLayout container, List<ContentInfo> entries, int from, int to) {
        for (int i = from; i < to; i++) {
            container.addView(createContentRow(entries.get(i)));
        }
    }

    private void updateShowMoreButton(Button button, int visibleCount, int totalCount) {
        int nextCount = LibraryContentRules.nextVisibleCount(visibleCount, totalCount);
        button.setText(getString(R.string.library_installed_show_more, nextCount - visibleCount));
    }

    private void analyzeMods(File directory) {
        Toast.makeText(requireContext(), R.string.global_wait, Toast.LENGTH_SHORT).show();
        PojavApplication.sExecutorService.execute(() -> {
            ContentDependencyAnalyzer.Report report = ContentDependencyAnalyzer.analyze(directory);
            Tools.runOnUiThread(() -> {
                if (!isAdded()) return;
                if (report.healthy()) {
                    Toast.makeText(requireContext(), getString(R.string.library_mods_healthy, report.mods.size()), Toast.LENGTH_LONG).show();
                    return;
                }
                String[] labels = new String[report.issues.size()];
                for (int i = 0; i < labels.length; i++) {
                    ContentDependencyAnalyzer.Issue issue = report.issues.get(i);
                    labels[i] = issue.severity + " | " + issue.title + "\n" + issue.detail;
                }
                Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                        .setTitle(R.string.library_dependency_report)
                        .setItems(labels, null)
                        .setPositiveButton(android.R.string.ok, null));
            });
        });
    }

    private String buildInstalledDetail(InstalledSection section) {
        if (section.fileCount == 0) {
            return "";
        }
        String size = formatSize(section.totalBytes);
        if (section.folderCount > 0) {
            return getString(R.string.library_installed_detail_with_folders, size, section.folderCount);
        }
        return getString(R.string.library_installed_detail, size);
    }

    private View createContentRow(ContentInfo info) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.bg_battly_form_section);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(10), 0, 0);
        row.setLayoutParams(params);

        LinearLayout content = new LinearLayout(requireContext());
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setOrientation(LinearLayout.HORIZONTAL);

        ImageView icon = new ImageView(requireContext());
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setImageResource(android.R.drawable.ic_menu_gallery);
        icon.setColorFilter(0xFF8DEEDC);
        icon.setPadding(dp(10), dp(10), dp(10), dp(10));
        icon.setBackgroundResource(R.drawable.bg_battly_profile_icon);
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(54), dp(54));
        iconParams.setMargins(0, 0, dp(12), 0);
        content.addView(icon, iconParams);

        LinearLayout details = new LinearLayout(requireContext());
        details.setOrientation(LinearLayout.VERTICAL);
        content.addView(details, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        LinearLayout top = new LinearLayout(requireContext());
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);

        TextView title = new TextView(requireContext());
        title.setText(info.name);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView badge = new TextView(requireContext());
        badge.setText(info.badge);
        badge.setTextColor(0xFF8DEEDC);
        badge.setTextSize(11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(badge);
        details.addView(top);

        TextView meta = new TextView(requireContext());
        meta.setText(info.metaLine(getString(info.enabled
                ? R.string.workspace_import_active : R.string.workspace_import_inactive)));
        meta.setTextColor(0xFF9FB8C5);
        meta.setTextSize(11);
        meta.setPadding(0, dp(2), 0, 0);
        details.addView(meta);

        if (Tools.isValidString(info.description)) {
            TextView description = new TextView(requireContext());
            description.setText(info.description);
            description.setTextColor(0xFFC7D4DF);
            description.setTextSize(12);
            description.setMaxLines(2);
            description.setPadding(0, dp(6), 0, 0);
            details.addView(description);
        }
        row.addView(content);
        loadContentIcon(icon, info);
        LinearLayout actions = new LinearLayout(requireContext());
        actions.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);
        actions.addView(actionButton(R.string.library_content_open, android.R.drawable.ic_menu_view,
                v -> Tools.openPath(requireContext(), info.file, false)));
        if (info.supportsToggle) {
            actions.addView(actionButton(info.enabled ? R.string.library_content_disable : R.string.library_content_enable,
                    info.enabled ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                    v -> toggleContent(info)));
        }
        actions.addView(actionButton(R.string.library_content_move, android.R.drawable.ic_menu_send,
                v -> showMoveContentDialog(info)));
        actions.addView(actionButton(R.string.library_content_delete, android.R.drawable.ic_menu_delete,
                v -> confirmDelete(info)));
        row.addView(actions);
        return row;
    }

    private void loadContentIcon(ImageView imageView, ContentInfo info) {
        String tag = info.file.getAbsolutePath() + ':' + info.file.lastModified();
        imageView.setTag(tag);
        PojavApplication.sExecutorService.execute(() -> {
            Bitmap bitmap = InstalledContentIconLoader.load(info.file, info.iconPath);
            if (bitmap == null) return;
            Tools.runOnUiThread(() -> {
                if (!isAdded() || !tag.equals(imageView.getTag())) return;
                imageView.clearColorFilter();
                imageView.setPadding(0, 0, 0, 0);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                imageView.setImageBitmap(bitmap);
            });
        });
    }

    private void selectInitialProfile() {
        LauncherProfiles.load();
        MinecraftProfile current = LauncherProfiles.getCurrentProfile();
        mSelectedProfile = current;
        mSelectedProfileKey = "";
        for (Map.Entry<String, MinecraftProfile> entry : LauncherProfiles.mainProfileJson.profiles.entrySet()) {
            if (entry.getValue() == current) {
                mSelectedProfileKey = entry.getKey();
                break;
            }
        }
        updateInstanceSelectorLabel();
    }

    private void selectProfile(String profileKey) {
        MinecraftProfile profile = resolveProfile(profileKey);
        if (profile == null) return;
        mSelectedProfileKey = profileKey;
        mSelectedProfile = profile;
        updateInstanceSelectorLabel();
    }

    private MinecraftProfile resolveProfile(String profileKey) {
        if (!Tools.isValidString(profileKey)) return null;
        LauncherProfiles.load();
        return LauncherProfiles.mainProfileJson.profiles.get(profileKey);
    }

    private void showInstanceSelector() {
        LauncherProfiles.load();
        List<Map.Entry<String, MinecraftProfile>> profiles = new ArrayList<>(
                LauncherProfiles.mainProfileJson.profiles.entrySet());
        profiles.sort(Comparator.comparing(entry -> profileLabel(entry.getValue()).toLowerCase(Locale.ROOT)));
        String[] labels = new String[profiles.size()];
        int selected = -1;
        for (int i = 0; i < profiles.size(); i++) {
            Map.Entry<String, MinecraftProfile> entry = profiles.get(i);
            labels[i] = profileLabel(entry.getValue());
            if (entry.getKey().equals(mSelectedProfileKey)) selected = i;
        }
        AlertDialog dialog = Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.library_instance_selector_title)
                .setSingleChoiceItems(labels, selected, (d, which) -> {
                    Map.Entry<String, MinecraftProfile> entry = profiles.get(which);
                    mSelectedProfileKey = entry.getKey();
                    mSelectedProfile = entry.getValue();
                    updateInstanceSelectorLabel();
                    displaySection();
                    d.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        Tools.styleDialog(dialog);
        dialog.show();
    }

    private void updateInstanceSelectorLabel() {
        if (mInstanceSelector == null || mSelectedProfile == null) return;
        InstanceSummary summary = new InstanceSummary(mSelectedProfile);
        String version = summary.version == null ? mSelectedProfile.lastVersionId : summary.version;
        String loader = summary.loader.isEmpty() ? "" : summary.loader + " · ";
        mInstanceSelector.setText((Tools.isValidString(mSelectedProfile.name) && !"(Default)".equalsIgnoreCase(mSelectedProfile.name)
                ? mSelectedProfile.name : getString(R.string.global_default))
                + "\n" + loader + (version == null ? "-" : version));
    }

    private String profileLabel(MinecraftProfile profile) {
        String name = profile == null || !Tools.isValidString(profile.name)
                ? getString(R.string.global_default)
                : profile.name;
        String version = profile == null || !Tools.isValidString(profile.lastVersionId)
                ? "-" : profile.lastVersionId;
        return name + " · " + version;
    }

    private Button actionButton(int textRes, int iconRes, View.OnClickListener listener) {
        Button button = new Button(requireContext());
        button.setText(textRes);
        button.setAllCaps(false);
        button.setTextColor(0xFF8DEEDC);
        button.setTextSize(11);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackgroundResource(R.drawable.bg_battly_button_secondary);
        Drawable icon = requireContext().getDrawable(iconRes);
        if (icon != null) {
            int size = dp(16);
            icon.setBounds(0, 0, size, size);
            icon.setTint(0xFF8DEEDC);
            button.setCompoundDrawables(icon, null, null, null);
            button.setCompoundDrawablePadding(dp(5));
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38));
        params.setMargins(dp(6), 0, 0, 0);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private ContentInfo readContentInfo(int titleRes, File file) {
        ContentInfo info = new ContentInfo();
        info.name = cleanFileName(file.getName());
        info.version = "";
        info.description = "";
        info.size = formatSize(getSize(file));
        info.file = file;
        info.sectionTitleRes = titleRes;
        info.supportsToggle = titleRes != R.string.world_manager_title;
        String lowerName = file.getName().toLowerCase(Locale.ROOT);
        info.enabled = !lowerName.endsWith(".disabledmod") && !lowerName.endsWith(".disabledshader")
                && !lowerName.endsWith(".disableddatapack");
        if (titleRes == R.string.library_installed_resourcepacks) {
            info.enabled = isResourcePackEnabled(file);
        }
        info.badge = titleRes == R.string.library_installed_mods ? "MOD"
                : titleRes == R.string.library_installed_resourcepacks ? "PACK"
                : titleRes == R.string.library_installed_shaders ? "SHADER"
                : titleRes == R.string.world_manager_title ? "WORLD" : "DATA";

        if (titleRes == R.string.library_installed_mods && lowerName.endsWith(".jar")) {
            applyModJson(info, readZipEntry(file, "fabric.mod.json"), "Fabric");
            applyModJson(info, readZipEntry(file, "quilt.mod.json"), "Quilt");
            applyMcModInfo(info, readZipEntry(file, "mcmod.info"));
            applyToml(info, readZipEntry(file, "META-INF/mods.toml"));
        }
        if ((titleRes == R.string.library_installed_resourcepacks
                || titleRes == R.string.library_installed_datapacks)
                && (lowerName.endsWith(".zip") || file.isDirectory())) {
            String packMeta = file.isDirectory()
                    ? readFile(new File(file, "pack.mcmeta"))
                    : readZipEntry(file, "pack.mcmeta");
            applyPackMeta(info, packMeta);
            info.iconPath = "pack.png";
        }
        if (titleRes == R.string.library_installed_shaders) {
            info.iconPath = "pack.png";
        }
        if (titleRes == R.string.world_manager_title) {
            info.iconPath = "icon.png";
        }
        return info;
    }

    private void applyModJson(ContentInfo info, String text, String loader) {
        if (text == null || Tools.isValidString(info.loader)) return;
        try {
            JSONObject object = new JSONObject(text);
            info.name = object.optString("name", object.optString("id", info.name));
            info.version = object.optString("version", info.version);
            info.description = object.optString("description", info.description);
            info.loader = loader;
            info.iconPath = readJsonIcon(object, info.iconPath);
            JSONObject depends = object.optJSONObject("depends");
            if (depends != null) {
                info.minecraft = depends.optString("minecraft", "");
            }
        } catch (Exception ignored) {
            applyJsonRegex(info, text, loader);
        }
    }

    private void applyMcModInfo(ContentInfo info, String text) {
        if (text == null || Tools.isValidString(info.loader)) return;
        try {
            JSONArray array = new JSONArray(text);
            if (array.length() == 0) return;
            JSONObject object = array.optJSONObject(0);
            if (object == null) return;
            info.name = object.optString("name", info.name);
            info.version = object.optString("version", info.version);
            info.description = object.optString("description", info.description);
            info.minecraft = object.optString("mcversion", info.minecraft);
            info.loader = "Forge";
            info.iconPath = object.optString("logoFile", info.iconPath);
        } catch (Exception ignored) {
            applyJsonRegex(info, text, "Forge");
        }
    }

    private void applyJsonRegex(ContentInfo info, String text, String loader) {
        Matcher nameMatcher = JSON_NAME.matcher(text);
        if (nameMatcher.find()) {
            info.name = nameMatcher.group(1);
            Matcher versionMatcher = JSON_VERSION.matcher(text);
            if (versionMatcher.find()) info.version = versionMatcher.group(1);
            info.loader = loader;
        }
    }

    private void applyToml(ContentInfo info, String text) {
        if (text == null || Tools.isValidString(info.loader)) return;
        Matcher nameMatcher = TOML_NAME.matcher(text);
        if (!nameMatcher.find()) return;
        info.name = nameMatcher.group(1);
        Matcher versionMatcher = TOML_VERSION.matcher(text);
        if (versionMatcher.find()) info.version = versionMatcher.group(1);
        Matcher descriptionMatcher = Pattern.compile("description\\s*=\\s*\"([^\"]+)\"", Pattern.DOTALL).matcher(text);
        if (descriptionMatcher.find()) info.description = descriptionMatcher.group(1).replace("\\n", " ").trim();
        Matcher loaderMatcher = Pattern.compile("modLoader\\s*=\\s*\"([^\"]+)\"").matcher(text);
        info.loader = loaderMatcher.find() ? loaderMatcher.group(1) : "Forge";
        Matcher iconMatcher = TOML_ICON.matcher(text);
        if (iconMatcher.find()) info.iconPath = iconMatcher.group(1);
    }

    private String readJsonIcon(JSONObject object, String fallback) {
        Object icon = object.opt("icon");
        if (icon instanceof String) return (String) icon;
        if (icon instanceof JSONObject) {
            JSONObject icons = (JSONObject) icon;
            String selected = fallback;
            int selectedSize = -1;
            java.util.Iterator<String> keys = icons.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                int size;
                try {
                    size = Integer.parseInt(key);
                } catch (NumberFormatException ignored) {
                    size = 0;
                }
                if (size >= selectedSize) {
                    selected = icons.optString(key, selected);
                    selectedSize = size;
                }
            }
            return selected;
        }
        JSONObject quiltLoader = object.optJSONObject("quilt_loader");
        if (quiltLoader != null) {
            JSONObject metadata = quiltLoader.optJSONObject("metadata");
            if (metadata != null) return readJsonIcon(metadata, fallback);
        }
        return fallback;
    }

    private void applyPackMeta(ContentInfo info, String text) {
        if (text == null) return;
        try {
            JSONObject pack = new JSONObject(text).optJSONObject("pack");
            if (pack == null) return;
            Object description = pack.opt("description");
            if (description instanceof JSONObject) {
                info.description = ((JSONObject) description).optString("text", "");
            } else if (description != null) {
                info.description = String.valueOf(description);
            }
            int format = pack.optInt("pack_format", -1);
            if (format >= 0) info.version = "pack_format " + format;
        } catch (Exception ignored) {
            Matcher description = Pattern.compile("\"description\"\\s*:\\s*\"([^\"]+)\"").matcher(text);
            if (description.find()) info.description = description.group(1);
        }
    }

    private String readZipEntry(File file, String entryName) {
        try (ZipFile zipFile = new ZipFile(file)) {
            ZipEntry entry = zipFile.getEntry(entryName);
            if (entry == null || entry.getSize() > 1024 * 1024) return null;
            try (InputStream inputStream = zipFile.getInputStream(entry)) {
                return Tools.read(inputStream);
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private String readFile(File file) {
        try {
            if (!file.exists() || !file.isFile()) return null;
            return Tools.read(file);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void toggleContent(ContentInfo info) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                if (info.sectionTitleRes == R.string.library_installed_resourcepacks) {
                    setResourcePackEnabled(info.file, !info.enabled);
                } else {
                    File target = getToggleTarget(info.file, info.sectionTitleRes, !info.enabled);
                    if (target == null || target.exists() || !info.file.renameTo(target)) {
                        throw new IllegalStateException();
                    }
                }
                Tools.runOnUiThread(() -> {
                    if (getView() == null) return;
                    Toast.makeText(requireContext(), R.string.library_content_updated, Toast.LENGTH_SHORT).show();
                    bindInstalledContent();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (getView() != null) Toast.makeText(requireContext(), R.string.global_error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private File getToggleTarget(File file, int sectionTitleRes, boolean enable) {
        String name = file.getName();
        File parent = file.getParentFile();
        if (parent == null) return null;
        if (sectionTitleRes == R.string.library_installed_mods) {
            if (enable && name.endsWith(".disabledmod")) {
                return new File(parent, name.substring(0, name.length() - ".disabledmod".length()) + ".jar");
            }
            if (!enable) {
                return new File(parent, cleanFileName(name) + ".disabledmod");
            }
        }
        String disabledSuffix = sectionTitleRes == R.string.library_installed_shaders ? ".disabledshader" : ".disableddatapack";
        if (enable && name.endsWith(disabledSuffix)) {
            return new File(parent, name.substring(0, name.length() - disabledSuffix.length()) + ".zip");
        }
        if (!enable) {
            return new File(parent, cleanFileName(name) + disabledSuffix);
        }
        return null;
    }

    private boolean isResourcePackEnabled(File file) {
        try {
            File options = new File(file.getParentFile().getParentFile(), "options.txt");
            if (!options.isFile()) return false;
            String text = Tools.read(options.getAbsolutePath());
            String name = file.getName();
            return text.contains("\"file/" + name + "\"") || text.contains("\"" + name + "\"");
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setResourcePackEnabled(File file, boolean enabled) throws Exception {
        File options = new File(file.getParentFile().getParentFile(), "options.txt");
        String text = options.isFile() ? Tools.read(options.getAbsolutePath()) : "";
        String name = file.getName();
        text = text.replace("\"file/" + name + "\",", "")
                .replace(",\"file/" + name + "\"", "")
                .replace("\"file/" + name + "\"", "")
                .replace("\"" + name + "\",", "")
                .replace(",\"" + name + "\"", "")
                .replace("\"" + name + "\"", "");
        if (enabled) {
            String entry = "\"file/" + name + "\"";
            if (text.contains("resourcePacks:[")) {
                text = text.replaceFirst("resourcePacks:\\[", Matcher.quoteReplacement("resourcePacks:[" + entry + ","));
                text = text.replace("resourcePacks:[" + entry + ",]", "resourcePacks:[" + entry + "]");
            } else {
                text += (text.endsWith("\n") || text.isEmpty() ? "" : "\n") + "resourcePacks:[" + entry + "]\n";
            }
        }
        Tools.write(options.getAbsolutePath(), text);
    }

    private void confirmDelete(ContentInfo info) {
        AlertDialog dialog = Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.library_content_delete)
                .setMessage(info.file.getName())
                .setPositiveButton(android.R.string.ok, (d, w) -> deleteContent(info.file))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        Tools.styleDialog(dialog);
        dialog.show();
    }

    private void deleteContent(File file) {
        PojavApplication.sExecutorService.execute(() -> {
            boolean ok = deleteRecursive(file);
            Tools.runOnUiThread(() -> {
                Toast.makeText(requireContext(), ok ? R.string.library_content_deleted : R.string.global_error, Toast.LENGTH_SHORT).show();
                bindInstalledContent();
            });
        });
    }

    private boolean deleteRecursive(File file) {
        if (file == null || !file.exists()) return true;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteRecursive(child)) return false;
                }
            }
        }
        return file.delete();
    }

    private void showMoveContentDialog(ContentInfo info) {
        if (LauncherProfiles.mainProfileJson == null) LauncherProfiles.load();
        List<MinecraftProfile> profiles = new ArrayList<>(LauncherProfiles.mainProfileJson.profiles.values());
        List<String> labels = new ArrayList<>();
        for (MinecraftProfile profile : profiles) {
            labels.add(profile.name);
        }
        AlertDialog dialog = Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.library_content_move)
                .setItems(labels.toArray(new String[0]), (d, which) -> moveContent(info, profiles.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        Tools.styleDialog(dialog);
        dialog.show();
    }

    private void moveContent(ContentInfo info, MinecraftProfile targetProfile) {
        PojavApplication.sExecutorService.execute(() -> {
            try {
                File targetDir = getSectionDirectory(targetProfile, info.sectionTitleRes);
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    throw new IllegalStateException(PojavApplication.getAppContext().getString(R.string.library_move_create_failed));
                }
                File target = new File(targetDir, info.file.getName());
                copyRecursive(info.file, target);
                deleteRecursive(info.file);
                Tools.runOnUiThread(() -> {
                    Toast.makeText(requireContext(), R.string.library_content_moved, Toast.LENGTH_SHORT).show();
                    bindInstalledContent();
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show());
            }
        });
    }

    private File getSectionDirectory(MinecraftProfile profile, int sectionTitleRes) {
        int type = sectionTitleRes == R.string.library_installed_mods ? SearchFilters.TYPE_MOD
                : sectionTitleRes == R.string.library_installed_resourcepacks ? SearchFilters.TYPE_RESOURCEPACK
                : sectionTitleRes == R.string.library_installed_shaders ? SearchFilters.TYPE_SHADER
                : sectionTitleRes == R.string.world_manager_title ? SearchFilters.TYPE_WORLD
                : SearchFilters.TYPE_DATAPACK;
        return WorkspaceImport.directory(Tools.getGameDirPath(profile), type);
    }

    private void copyRecursive(File source, File target) throws Exception {
        if (source.isDirectory()) {
            if (!target.exists() && !target.mkdirs()) throw new IllegalStateException(PojavApplication.getAppContext().getString(R.string.library_move_copy_failed));
            File[] children = source.listFiles();
            if (children != null) {
                for (File child : children) copyRecursive(child, new File(target, child.getName()));
            }
            return;
        }
        try (FileInputStream input = new FileInputStream(source);
             FileOutputStream output = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
    }

    private String cleanFileName(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private long getSize(File file) {
        if (file == null || !file.exists()) return 0L;
        if (file.isFile()) return file.length();
        File[] children = file.listFiles();
        if (children == null) return 0L;
        long size = 0L;
        for (File child : children) {
            size += getSize(child);
        }
        return size;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        double kb = bytes / 1024d;
        if (kb < 1024d) return String.format(Locale.ROOT, "%.1f KB", kb);
        double mb = kb / 1024d;
        if (mb < 1024d) return String.format(Locale.ROOT, "%.1f MB", mb);
        return String.format(Locale.ROOT, "%.1f GB", mb / 1024d);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static class ContentInfo {
        String name;
        String version;
        String loader;
        String minecraft;
        String description;
        String size;
        String badge;
        String iconPath;
        File file;
        int sectionTitleRes;
        boolean enabled;
        boolean supportsToggle;

        String metaLine(String status) {
            StringBuilder builder = new StringBuilder();
            if (Tools.isValidString(version)) builder.append(version);
            if (Tools.isValidString(loader)) append(builder, loader);
            if (Tools.isValidString(minecraft)) append(builder, "MC " + minecraft);
            append(builder, size);
            if (supportsToggle) append(builder, status);
            return builder.toString();
        }

        private static void append(StringBuilder builder, String value) {
            if (!Tools.isValidString(value)) return;
            if (builder.length() > 0) builder.append(" · ");
            builder.append(value);
        }
    }

    private static class InstalledSection {
        final int titleRes;
        final File directory;
        final int fileCount;
        final int folderCount;
        final long totalBytes;
        final List<ContentInfo> entries;
        String worldLabel;

        InstalledSection(int titleRes, File directory, int fileCount, int folderCount, long totalBytes, List<ContentInfo> entries) {
            this.titleRes = titleRes;
            this.directory = directory;
            this.fileCount = fileCount;
            this.folderCount = folderCount;
            this.totalBytes = totalBytes;
            this.entries = entries;
        }
    }

}
