package net.kdt.pojavlaunch.fragments;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;

public class ControlHubFragment extends Fragment {
    public static final String TAG = "ControlHubFragment";

    public ControlHubFragment() {
        super(R.layout.fragment_control_hub);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Glide.with(this).load(R.drawable.bg_battly_custom_03)
                .into((ImageView) view.findViewById(R.id.bui_action_cover));
        view.findViewById(R.id.bui_control_editor).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CustomControlsActivity.class)));
        LinearLayout row = view.findViewById(R.id.bui_action_cards);
        if (getResources().getConfiguration().screenWidthDp < 560) row.setOrientation(LinearLayout.VERTICAL);
        addAction(row, R.drawable.bui_layers, R.string.touch_profiles, R.string.touch_profiles_desc,
                v -> startActivity(new Intent(requireContext(), CustomControlsActivity.class)
                        .putExtra(CustomControlsActivity.EXTRA_PROFILES, true)));
        addAction(row, R.drawable.bui_globe, R.string.control_hub_marketplace_title,
                R.string.control_hub_marketplace_desc, v -> Tools.swapFragment(requireActivity(),
                        ControlMarketplaceFragment.class, ControlMarketplaceFragment.TAG, null));
        addAction(row, R.drawable.bui_gamepad_2, R.string.controller_configurator_title,
                R.string.control_hub_mapper_desc, v -> Tools.swapFragment(requireActivity(),
                        GamepadMapperFragment.class, GamepadMapperFragment.TAG, null));
    }

    @Override
    public void onResume() {
        super.onResume();
        String path = LauncherPreferences.PREF_DEFAULTCTRL_PATH;
        String name = Tools.isValidString(path) ? new File(path).getName() : "";
        if (name.endsWith(".json")) name = name.substring(0, name.length() - 5);
        TextView label = requireView().findViewById(R.id.bui_control_name);
        label.setText(name.isEmpty() || "default".equalsIgnoreCase(name) ? getString(R.string.global_default) : name);
    }

    private void addAction(LinearLayout row, int icon, int title, int description, View.OnClickListener action) {
        LinearLayout item = new LinearLayout(requireContext());
        item.setOrientation(LinearLayout.VERTICAL);
        item.setPadding(dp(13), dp(13), dp(13), dp(13));
        item.setBackground(LauncherUi.shape(requireContext(), 0xf019252c, 0x29ffffff, 8));
        net.kdt.pojavlaunch.utils.LauncherMotion.press(item);
        item.setFocusable(true);
        item.setOnClickListener(action);
        TextView heading = new TextView(requireContext());
        heading.setText(title);
        if (title == R.string.touch_profiles) net.kdt.pojavlaunch.utils.NewFeatureBadge.apply(heading);
        heading.setTextColor(0xffffffff);
        heading.setTextSize(15);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setCompoundDrawablePadding(dp(8));
        heading.setCompoundDrawablesRelative(LauncherUi.icon(requireContext(), icon, 22, LauncherUi.MINT),
                null, LauncherUi.icon(requireContext(), R.drawable.bui_chevron_right, 16, LauncherUi.MUTED), null);
        item.addView(heading);
        TextView body = new TextView(requireContext());
        body.setPadding(0, dp(9), 0, 0);
        body.setText(description);
        body.setTextSize(12);
        body.setTextColor(LauncherUi.MUTED);
        item.addView(body);
        boolean horizontal = row.getOrientation() == LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams params = horizontal ? new LinearLayout.LayoutParams(0, -1, 1)
                : new LinearLayout.LayoutParams(-1, -2);
        if (row.getChildCount() != 0) {
            if (horizontal) params.setMarginStart(dp(10));
            else params.topMargin = dp(8);
        }
        row.addView(item, params);
    }

    private int dp(int value) {
        return LauncherUi.dp(requireContext(), value);
    }
}
