package net.kdt.pojavlaunch.fragments;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.utils.BattlyBackgrounds;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

public class BackgroundSettingsFragment extends Fragment {
    private GridLayout mGrid;
    private TextView mPlusStatus;
    private final ActivityResultLauncher<String[]> mPickBackgroundLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onCustomBackgroundPicked);

    public BackgroundSettingsFragment() {
        super(R.layout.fragment_background_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mGrid = view.findViewById(R.id.background_settings_grid);
        bindSkinOption(view, R.id.home_skin_toggle, HomePortrait.VISIBLE, R.drawable.bui_shirt, true);
        bindSkinOption(view, R.id.home_skin_random, HomePortrait.RANDOM, R.drawable.bui_refresh_cw, false);
        bindSkinOption(view, R.id.home_skin_animate, HomePortrait.ANIMATE, R.drawable.bui_sparkles, true);
        ImageView icon = view.findViewById(android.R.id.icon);
        icon.setImageResource(R.drawable.bui_palette);
        icon.setColorFilter(0xffffffff);
        ((TextView) view.findViewById(android.R.id.title)).setText(R.string.battly_background_settings_title);
        mPlusStatus = view.findViewById(android.R.id.summary);
        boolean initial = BattlyPlusManager.isPlus(requireContext());
        bindPlusStatus(initial);
        populateGrid();
        BattlyPlusManager.refreshAsync(requireContext(), plus -> {
            if (getView() != view || initial == plus) return;
            bindPlusStatus(plus);
            populateGrid();
        });
    }

    private void bindSkinOption(View root, int id, String key, int icon, boolean defaultValue) {
        androidx.appcompat.widget.SwitchCompat toggle = root.findViewById(id);
        toggle.setTag(key);
        toggle.setCompoundDrawablesRelative(LauncherUi.icon(requireContext(), icon, 18, 0xffffffff), null, null, null);
        toggle.setChecked(LauncherPreferences.DEFAULT_PREF.getBoolean(key, defaultValue));
        toggle.setOnCheckedChangeListener((button, checked) ->
                LauncherPreferences.DEFAULT_PREF.edit().putBoolean(key, checked).apply());
    }

    void focusOption(String key) {
        if (mGrid == null) return;
        View target = "background".equals(key) ? mGrid.getChildAt(0) : requireView().findViewWithTag(key);
        if (target != null) {
            androidx.core.view.OneShotPreDrawListener.add(target, () ->
                    target.requestRectangleOnScreen(new android.graphics.Rect(0, 0,
                            target.getWidth(), target.getHeight()), true));
        }
    }

    @Override public void onDestroyView() {
        mGrid = null;
        mPlusStatus = null;
        super.onDestroyView();
    }

    private void populateGrid() {
        BattlyBackgrounds.populateOptions(
                requireContext(),
                mGrid,
                null,
                this::applyLauncherBackground,
                true,
                () -> {
                    if (!BattlyPlusManager.isPlus(requireContext())) {
                        Toast.makeText(requireContext(), R.string.battly_plus_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    mPickBackgroundLauncher.launch(new String[]{
                            "image/*",
                            "image/gif",
                            "video/*",
                            "video/mp4",
                            "video/webm"
                    });
                });
    }

    private void onCustomBackgroundPicked(@Nullable Uri uri) {
        if (uri == null || getView() == null) {
            return;
        }
        try {
            BattlyBackgrounds.saveCustomBackground(requireContext(), uri);
            applyLauncherBackground();
            populateGrid();
            Toast.makeText(requireContext(), R.string.battly_background_applied, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Tools.showError(requireContext(), getString(R.string.battly_background_custom_failed), e);
        }
    }

    private void bindPlusStatus(boolean plus) {
        if (mPlusStatus == null) {
            return;
        }
        mPlusStatus.setText(plus
                ? R.string.battly_background_plus_active
                : R.string.battly_background_plus_locked_desc);
        mPlusStatus.setTextColor(plus ? 0xff92efd2 : 0xffc7d4df);
    }

    private void applyLauncherBackground() {
        if (requireActivity() instanceof LauncherActivity) {
            ((LauncherActivity) requireActivity()).applyLauncherBackground();
        } else {
            BattlyBackgrounds.applySelectedBackground(requireContext(), requireActivity().findViewById(R.id.launcher_background));
        }
    }
}
