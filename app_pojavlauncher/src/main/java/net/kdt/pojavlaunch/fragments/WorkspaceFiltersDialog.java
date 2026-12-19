package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDialog;
import androidx.appcompat.widget.ListPopupWindow;
import androidx.core.widget.TextViewCompat;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackApi;
import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchCategory;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.profiles.VersionSelectorDialog;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.views.CenteredIconLabel;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class WorkspaceFiltersDialog extends AppCompatDialog {
    private static final int[] SOURCES = {SearchFilters.SOURCE_ANY, Constants.SOURCE_MODRINTH,
            Constants.SOURCE_CURSEFORGE};
    private static final String[] LOADERS = {"", "Fabric", "Forge", "NeoForge", "Quilt"};
    private static final int[] LOADER_ICONS = {R.drawable.bui_layers, R.drawable.ic_fabric,
            R.drawable.ic_loader_forge, R.drawable.ic_loader_neoforge, R.drawable.ic_quilt};

    private final ModpackApi api;
    private final SearchFilters applied;
    private final LinearLayout sources, loaders;
    private final TextView version, category;
    private final View clearVersion;
    private int source;
    private String loader, mcVersion;
    private SearchCategory selectedCategory;
    private int categoryRequest;

    WorkspaceFiltersDialog(Context context, ModpackApi api, SearchFilters applied, Runnable search) {
        super(context, R.style.BattlyDialog);
        this.api = api;
        this.applied = applied;
        source = applied.source;
        loader = applied.loader;
        mcVersion = applied.mcVersion;
        selectedCategory = applied.category;
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_mod_filters);
        Window window = getWindow();
        window.setBackgroundDrawableResource(R.drawable.bg_ingame_drawer);
        window.setLayout(Math.min(dp(context, 604), context.getResources().getDisplayMetrics().widthPixels
                - dp(context, 32)), ViewGroup.LayoutParams.WRAP_CONTENT);
        setCanceledOnTouchOutside(true);
        sources = findViewById(R.id.filter_sources);
        loaders = findViewById(R.id.filter_loaders);
        version = findViewById(R.id.search_mod_mc_version_button);
        clearVersion = findViewById(R.id.filter_clear_version);
        category = findViewById(R.id.filter_category);
        for (int id : SOURCES) {
            if (applied.isWorld() && id != Constants.SOURCE_CURSEFORGE) continue;
            option(sources, context.getString(sourceName(id)), sourceIcon(id), id, v -> {
                if (source == id) return;
                source = id;
                selectedCategory = null;
                highlight(sources, id);
                loadCategories();
            });
        }
        if (applied.isMod() || applied.isModpack()) {
            for (int i = 0; i < LOADERS.length; i++) {
                String value = LOADERS[i].toLowerCase(java.util.Locale.ROOT);
                option(loaders, i == 0 ? context.getString(R.string.log_viewer_filter_all) : LOADERS[i],
                        LOADER_ICONS[i], value, v -> {
                            loader = value;
                            highlight(loaders, loader);
                        });
            }
        } else {
            loaders.setVisibility(View.GONE);
            findViewById(R.id.filter_loaders_label).setVisibility(View.GONE);
        }
        version.setOnClickListener(v -> VersionSelectorDialog.open(context, true, (id, snapshot) -> {
            mcVersion = id;
            showVersion();
        }));
        clearVersion.setOnClickListener(v -> {
            mcVersion = null;
            showVersion();
        });
        findViewById(R.id.filter_close).setOnClickListener(v -> cancel());
        findViewById(R.id.search_mod_reset_filters).setOnClickListener(v -> {
            source = applied.isWorld() ? Constants.SOURCE_CURSEFORGE : SearchFilters.SOURCE_ANY;
            loader = SearchFilters.LOADER_ANY;
            selectedCategory = null;
            mcVersion = null;
            render();
        });
        findViewById(R.id.search_mod_apply_filters).setOnClickListener(v -> {
            applied.source = source;
            applied.loader = loader;
            applied.mcVersion = mcVersion;
            applied.category = selectedCategory;
            dismiss();
            search.run();
        });
        render();
    }

    private void render() {
        highlight(sources, source);
        highlight(loaders, loader);
        showVersion();
        loadCategories();
    }

    private void showVersion() {
        boolean chosen = Tools.isValidString(mcVersion);
        version.setText(chosen ? mcVersion : getContext().getString(R.string.global_select));
        version.setCompoundDrawablesRelative(LauncherUi.icon(getContext(), R.drawable.minecraft_grass_block, 20, 0),
                null, chosen ? null : LauncherUi.icon(getContext(), R.drawable.bui_chevron_down, 17, LauncherUi.MINT), null);
        clearVersion.setVisibility(chosen ? View.VISIBLE : View.GONE);
    }

    private void option(LinearLayout group, String label, int icon, Object tag, View.OnClickListener action) {
        Context c = group.getContext();
        TextView button = new CenteredIconLabel(c, null);
        button.setText(label);
        button.setTextSize(13);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setCompoundDrawablePadding(dp(c, 6));
        button.setPadding(dp(c, 5), 0, dp(c, 5), 0);
        button.setFocusable(true);
        button.setTag(tag);
        button.setContentDescription(label);
        button.setCompoundDrawablesRelative(LauncherUi.icon(c, icon, 19, 0), null, null, null);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(button, 10, 13, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        button.setOnClickListener(action);
        LauncherMotion.press(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(c, 42), 1);
        if (group.getChildCount() != 0) params.setMarginStart(dp(c, 7));
        group.addView(button, params);
    }

    private void highlight(LinearLayout group, Object selected) {
        for (int i = 0; i < group.getChildCount(); i++) {
            TextView option = (TextView) group.getChildAt(i);
            boolean active = option.getTag().equals(selected);
            option.setSelected(active);
            option.setTextColor(active ? LauncherUi.MINT : Color.WHITE);
            option.setBackgroundResource(active ? R.drawable.bui_selected : R.drawable.bui_surface);
        }
    }

    private void loadCategories() {
        int request = ++categoryRequest;
        category.setEnabled(false);
        category.setAlpha(0.65f);
        category.setOnClickListener(null);
        if (source == SearchFilters.SOURCE_ANY) {
            category.setText(R.string.search_filter_all_categories);
            return;
        }
        category.setText(R.string.search_filter_loading_categories);
        SearchFilters query = new SearchFilters();
        query.source = source;
        query.contentType = applied.contentType;
        PojavApplication.sExecutorService.execute(() -> {
            SearchCategory[] items;
            try {
                items = api.getCategories(query);
            } catch (RuntimeException error) {
                android.util.Log.w(SearchModFragment.TAG, "Unable to load filter categories", error);
                items = null;
            }
            SearchCategory[] results = items;
            Tools.runOnUiThread(() -> {
                if (request != categoryRequest || !isShowing()) return;
                if (results == null || results.length == 0) {
                    category.setText(selectedCategory == null ? getContext().getString(R.string.global_retry)
                            : selectedCategory.name);
                    category.setEnabled(true);
                    category.setAlpha(1f);
                    category.setOnClickListener(v -> loadCategories());
                    return;
                }
                String[] labels = new String[results.length + 1];
                labels[0] = getContext().getString(R.string.search_filter_all_categories);
                for (int i = 0; i < results.length; i++) labels[i + 1] = results[i].name;
                category.setText(selectedCategory == null ? labels[0] : selectedCategory.name);
                category.setEnabled(true);
                category.setAlpha(1f);
                category.setOnClickListener(v -> {
                    int checked = 0;
                    for (int i = 0; selectedCategory != null && i < results.length; i++) {
                        if (selectedCategory.id.equals(results[i].id)) checked = i + 1;
                    }
                    choose(category, labels, checked, index -> {
                        selectedCategory = index == 0 ? null : results[index - 1];
                        category.setText(labels[index]);
                    });
                });
            });
        });
    }

    static int sourceName(int id) {
        if (id == Constants.SOURCE_MODRINTH) return R.string.search_filter_source_modrinth;
        if (id == Constants.SOURCE_CURSEFORGE) return R.string.search_filter_source_curseforge;
        return R.string.search_filter_source_any;
    }

    static int sourceIcon(int id) {
        if (id == Constants.SOURCE_MODRINTH) return R.drawable.ic_modrinth;
        if (id == Constants.SOURCE_CURSEFORGE) return R.drawable.ic_curseforge;
        return R.drawable.bui_boxes;
    }

    static void chooseSource(View anchor, SearchFilters filters, Runnable search) {
        String[] names = new String[SOURCES.length];
        int current = 0;
        for (int i = 0; i < SOURCES.length; i++) {
            names[i] = anchor.getContext().getString(sourceName(SOURCES[i]));
            if (filters.source == SOURCES[i]) current = i;
        }
        choose(anchor, names, current, index -> {
            if (filters.source == SOURCES[index]) return;
            filters.source = SOURCES[index];
            filters.category = null;
            search.run();
        });
    }

    interface Selection { void pick(int position); }

    static void choose(View anchor, String[] labels, int checked, Selection callback) {
        Context c = anchor.getContext();
        ListPopupWindow popup = new ListPopupWindow(c);
        popup.setAnchorView(anchor);
        popup.setModal(true);
        popup.setDropDownGravity(Gravity.END);
        popup.setWidth(Math.max(anchor.getWidth(), dp(c, 194)));
        popup.setBackgroundDrawable(LauncherUi.shape(c, 0xff101a21, 0xff34434b, 8));
        popup.setAdapter(new ArrayAdapter<String>(c, R.layout.item_bui_option, labels) {
            @NonNull @Override public View getView(int position, View recycled, @NonNull ViewGroup parent) {
                TextView row = recycled == null ? LauncherUi.label(c, "", 13, Color.WHITE) : (TextView) recycled;
                row.setPaddingRelative(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
                row.setMinHeight(dp(c, 44));
                row.setMaxLines(2);
                row.setText(getItem(position));
                row.setTextColor(position == checked ? LauncherUi.MINT : Color.WHITE);
                row.setCompoundDrawablesRelative(null, null, position == checked
                        ? LauncherUi.icon(c, R.drawable.bui_check, 16, LauncherUi.MINT) : null, null);
                return row;
            }
        });
        popup.setOnItemClickListener((parent, view, position, id) -> {
            popup.dismiss();
            callback.pick(position);
        });
        popup.show();
        popup.setSelection(checked);
    }
}
