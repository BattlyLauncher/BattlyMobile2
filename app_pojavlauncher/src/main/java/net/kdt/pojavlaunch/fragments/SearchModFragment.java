package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.ModItemAdapter;
import net.kdt.pojavlaunch.modloaders.modpacks.api.CommonApi;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackApi;
import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;

public class SearchModFragment extends Fragment implements ModItemAdapter.SearchResultCallback {

    public static final String TAG = "SearchModFragment";
    public static final String ARG_CONTENT_TYPE = "content_type";
    static final String PROFILE = "workspace_instance";
    private WorkspaceFiltersDialog filtersDialog;
    private EditText mSearchEditText;
    private RecyclerView mRecyclerview;
    private ModItemAdapter mModItemAdapter;
    private ProgressBar mSearchProgressBar;
    private TextView mStatusTextView;
    private TextView mSubtitleTextView;
    private ColorStateList mDefaultTextColor;

    private ModpackApi modpackApi;

    private final SearchFilters mSearchFilters;

    public SearchModFragment() {
        super(R.layout.fragment_mod_search);
        mSearchFilters = new SearchFilters();
        mSearchFilters.contentType = SearchFilters.TYPE_MODPACK;
    }

    public static Bundle createArguments(int contentType) {
        Bundle bundle = new Bundle();
        bundle.putInt(ARG_CONTENT_TYPE, contentType);
        return bundle;
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        modpackApi = new CommonApi(context.getString(R.string.curseforge_api_key));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle arguments = getArguments();
        if (arguments != null) {
            mSearchFilters.contentType = arguments.getInt(ARG_CONTENT_TYPE, SearchFilters.TYPE_MODPACK);
        }

        boolean embedded = arguments != null && arguments.containsKey(PROFILE);
        if (embedded) {
            mSearchFilters.targetProfile = arguments.getString(PROFILE);
            mSearchFilters.source = mSearchFilters.isWorld() ? Constants.SOURCE_CURSEFORGE : Constants.SOURCE_MODRINTH;
            mSearchFilters.order = SearchFilters.DOWNLOADS;
            if (!mSearchFilters.isModpack() && Tools.isValidString(mSearchFilters.targetProfile)) {
                LauncherProfiles.load();
                net.kdt.pojavlaunch.utils.InstanceSummary info = new net.kdt.pojavlaunch.utils.InstanceSummary(
                        LauncherProfiles.mainProfileJson.profiles.get(mSearchFilters.targetProfile));
                mSearchFilters.mcVersion = info.version;
                if (mSearchFilters.isMod()) mSearchFilters.loader = info.loader.toLowerCase(java.util.Locale.ROOT);
            }
        }
        mModItemAdapter = new ModItemAdapter(getResources(), modpackApi, this);
        ProgressKeeper.addTaskCountListener(mModItemAdapter);
        mSearchEditText = view.findViewById(R.id.search_mod_edittext);
        mSearchProgressBar = view.findViewById(R.id.search_mod_progressbar);
        mRecyclerview = view.findViewById(R.id.search_mod_list);
        mStatusTextView = view.findViewById(R.id.search_mod_status_text);
        mSubtitleTextView = view.findViewById(R.id.search_mod_subtitle);

        mDefaultTextColor = mStatusTextView.getTextColors();
        if (mSubtitleTextView != null) mSubtitleTextView.setText(getSubtitleRes());
        mSearchEditText.setHint(R.string.workspace_search_id_hint);
        if (embedded) {
            mSubtitleTextView.setVisibility(View.GONE);
        }

        int spans = getResources().getConfiguration().screenWidthDp < (embedded ? 685 : 540) ? 1 : 2;
        GridLayoutManager layoutManager = new GridLayoutManager(getContext(), spans);
        layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return mModItemAdapter.isFullSpanPosition(position) ? spans : 1;
            }
        });
        mRecyclerview.setLayoutManager(layoutManager);
        mRecyclerview.setAdapter(mModItemAdapter);

        mSearchEditText.setOnEditorActionListener((v, actionId, event) -> {
            searchMods(mSearchEditText.getText().toString());
            Tools.hideKeyboard(mSearchEditText);
            return true;
        });

        Runnable search = () -> searchMods(mSearchEditText.getText().toString());
        TextView filterButton = view.findViewById(R.id.search_mod_filter_button);
        filterButton.setOnClickListener(v -> {
            Tools.hideKeyboard(mSearchEditText);
            if (filtersDialog != null) return;
            filtersDialog = new WorkspaceFiltersDialog(requireContext(), modpackApi, mSearchFilters, search);
            filtersDialog.setOnDismissListener(dialog -> filtersDialog = null);
            filtersDialog.show();
        });
        if (!mSearchFilters.isWorld()) {
            view.findViewById(R.id.bui_source).setOnClickListener(v -> {
                Tools.hideKeyboard(mSearchEditText);
                WorkspaceFiltersDialog.chooseSource(v, mSearchFilters, search);
            });
        }
        TextView order = view.findViewById(R.id.bui_sort);
        String[] labels = {getString(R.string.bui_search), getString(R.string.bui_popular), getString(R.string.bui_recent)};
        order.setText(labels[mSearchFilters.order]);
        order.setOnClickListener(v -> {
            Tools.hideKeyboard(mSearchEditText);
            WorkspaceFiltersDialog.choose(v, labels, mSearchFilters.order, which -> {
                mSearchFilters.order = which;
                order.setText(labels[which]);
                search.run();
            });
        });
        if (getResources().getConfiguration().screenWidthDp < 715) {
            filterButton.setContentDescription(filterButton.getText());
            filterButton.setText(null);
            filterButton.setCompoundDrawablePadding(0);
        }
        searchMods(null);
    }

    @Override
    public void onDestroyView() {
        ProgressKeeper.removeTaskCountListener(mModItemAdapter);
        if (filtersDialog != null) {
            filtersDialog.setOnDismissListener(null);
            filtersDialog.dismiss();
            filtersDialog = null;
        }
        mModItemAdapter.release();
        mRecyclerview.setAdapter(null);
        mRecyclerview = null;
        super.onDestroyView();
    }

    @Override
    public void onSearchFinished() {
        mSearchProgressBar.setVisibility(View.GONE);
        mStatusTextView.setVisibility(View.GONE);
    }

    @Override
    public void onSearchError(int error) {
        mSearchProgressBar.setVisibility(View.GONE);
        mStatusTextView.setVisibility(View.VISIBLE);
        switch (error) {
            case ERROR_INTERNAL:
                mStatusTextView.setTextColor(Color.RED);
                mStatusTextView.setText(getErrorRes());
                break;
            case ERROR_NO_RESULTS:
                mStatusTextView.setTextColor(mDefaultTextColor);
                mStatusTextView.setText(getNoResultsRes());
                break;
        }
    }

    @Override public boolean isInstalled(String title) {
        return getParentFragment() instanceof LibraryCenterFragment
                && ((LibraryCenterFragment) getParentFragment()).isInstalled(title);
    }

    void refreshInstalled() {
        if (mRecyclerview == null) return;
        for (int i = 0; i < mRecyclerview.getChildCount(); i++) {
            RecyclerView.ViewHolder holder = mRecyclerview.getChildViewHolder(mRecyclerview.getChildAt(i));
            if (holder instanceof ModItemAdapter.ViewHolder) ((ModItemAdapter.ViewHolder) holder).updateInstalled();
        }
    }

    private void searchMods(String name) {
        TextView source = requireView().findViewById(R.id.bui_source);
        source.setText(WorkspaceFiltersDialog.sourceName(mSearchFilters.source));
        int art = WorkspaceFiltersDialog.sourceIcon(mSearchFilters.source);
        source.setCompoundDrawablesRelative(LauncherUi.icon(requireContext(), art, 16, 0), null, null, null);
        TextView filters = requireView().findViewById(R.id.search_mod_filter_button);
        boolean active = mSearchFilters.category != null || Tools.isValidString(mSearchFilters.mcVersion)
                || Tools.isValidString(mSearchFilters.loader);
        filters.setSelected(active);
        filters.setBackgroundResource(active ? R.drawable.bui_selected : R.drawable.bui_surface);
        filters.setTextColor(active ? LauncherUi.MINT : Color.WHITE);
        filters.setCompoundDrawablesRelative(LauncherUi.icon(requireContext(), R.drawable.bui_sliders_horizontal,
                18, active ? LauncherUi.MINT : Color.WHITE), null, null, null);
        if (mSubtitleTextView.getVisibility() == View.GONE) {
            StringBuilder hint = new StringBuilder(getString(R.string.bui_search));
            if (Tools.isValidString(mSearchFilters.loader)) hint.append(" · ").append(toLoaderLabel(mSearchFilters.loader));
            if (Tools.isValidString(mSearchFilters.mcVersion)) hint.append(" · ").append(mSearchFilters.mcVersion);
            if (mSearchFilters.category != null) hint.append(" · ").append(mSearchFilters.category.name);
            mSearchEditText.setHint(hint.toString());
        }
        mStatusTextView.setVisibility(View.GONE);
        mSearchProgressBar.setVisibility(View.VISIBLE);
        mSearchFilters.name = name == null ? "" : name;
        mModItemAdapter.performSearchQuery(mSearchFilters);
        mModItemAdapter.loadNativeAds(requireActivity(),
                getString(R.string.battly_workspace_native_ad_unit_id));
    }

    private String toLoaderLabel(String loader) {
        if ("forge".equalsIgnoreCase(loader))
            return "Forge";
        if ("fabric".equalsIgnoreCase(loader))
            return "Fabric";
        if ("quilt".equalsIgnoreCase(loader))
            return "Quilt";
        if ("neoforge".equalsIgnoreCase(loader))
            return "NeoForge";
        return loader;
    }

    private int getSubtitleRes() {
        switch (mSearchFilters.contentType) {
            case SearchFilters.TYPE_MOD:
                return R.string.search_mod_subtitle;
            case SearchFilters.TYPE_RESOURCEPACK:
                return R.string.search_resourcepack_subtitle;
            case SearchFilters.TYPE_SHADER:
                return R.string.search_shader_subtitle;
            case SearchFilters.TYPE_DATAPACK:
                return R.string.search_datapack_subtitle;
            case SearchFilters.TYPE_WORLD:
                return R.string.search_world_subtitle;
            case SearchFilters.TYPE_MODPACK:
            default:
                return R.string.search_modpack_subtitle;
        }
    }

    private int getNoResultsRes() {
        switch (mSearchFilters.contentType) {
            case SearchFilters.TYPE_MOD:
                return R.string.search_mod_no_result;
            case SearchFilters.TYPE_RESOURCEPACK:
                return R.string.search_resourcepack_no_result;
            case SearchFilters.TYPE_SHADER:
                return R.string.search_shader_no_result;
            case SearchFilters.TYPE_DATAPACK:
                return R.string.search_datapack_no_result;
            case SearchFilters.TYPE_WORLD:
                return R.string.search_world_no_result;
            case SearchFilters.TYPE_MODPACK:
            default:
                return R.string.search_modpack_no_result;
        }
    }

    private int getErrorRes() {
        switch (mSearchFilters.contentType) {
            case SearchFilters.TYPE_MOD:
                return R.string.search_mod_error;
            case SearchFilters.TYPE_RESOURCEPACK:
                return R.string.search_resourcepack_error;
            case SearchFilters.TYPE_SHADER:
                return R.string.search_shader_error;
            case SearchFilters.TYPE_DATAPACK:
                return R.string.search_datapack_error;
            case SearchFilters.TYPE_WORLD:
                return R.string.search_world_error;
            case SearchFilters.TYPE_MODPACK:
            default:
                return R.string.search_modpack_error;
        }
    }
}
