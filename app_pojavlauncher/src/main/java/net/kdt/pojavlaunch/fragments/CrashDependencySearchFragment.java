package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

/** Reuse the catalog's instance filters, version picker and explicit install flow. */
public final class CrashDependencySearchFragment extends SearchModFragment {
    private static final String QUERY = "crash_dependency";

    public static Bundle arguments(String profileKey, String dependency) {
        Bundle args = createArguments(SearchFilters.TYPE_MOD);
        args.putString(PROFILE, profileKey);
        args.putString(QUERY, dependency);
        return args;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        EditText search = view.findViewById(R.id.search_mod_edittext);
        search.setText(requireArguments().getString(QUERY));
        search.onEditorAction(EditorInfo.IME_ACTION_SEARCH);
    }
}
