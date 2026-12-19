package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.GridLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.horizon.HorizonRuntime;
import net.kdt.pojavlaunch.utils.LauncherUi;

public class ProfileTypeSelectFragment extends Fragment {
    public static final String TAG = "ProfileTypeSelectFragment";
    public ProfileTypeSelectFragment() {
        super(R.layout.fragment_profile_type);
    }
    public ProfileTypeSelectFragment(int layout) {
        super(layout);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        View horizon = view.findViewById(R.id.horizon_profile);
        horizon.setVisibility(HorizonRuntime.isAvailable(view.getContext()) ? View.VISIBLE : View.GONE);
        configureGrid(view.findViewById(R.id.profile_type_base_grid), horizon.getVisibility() == View.VISIBLE);
        configureGrid(view.findViewById(R.id.profile_type_modded_grid), true);

        horizon.setOnClickListener(v -> Tools.swapFragment(requireActivity(), HorizonInstallFragment.class,
                HorizonInstallFragment.TAG, null));
        view.findViewById(R.id.vanilla_profile).setOnClickListener(v -> Tools.swapFragment(requireActivity(), VanillaInstallFragment.class,
                VanillaInstallFragment.TAG, null));

        // NOTE: Special care needed! If you wll decide to add these to the back stack, please read
        // the comment in FabricInstallFragment.onDownloadFinished() and amend the code
        // in FabricInstallFragment.onDownloadFinished() and ModVersionListFragment.onDownloadFinished()
        view.findViewById(R.id.optifine_profile).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), OptiFineInstallFragment.class, OptiFineInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_fabric).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), FabricInstallFragment.class, FabricInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_forge).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), ForgeInstallFragment.class, ForgeInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_neoforge).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), NeoForgeInstallFragment.class, NeoForgeInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_modpack).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), ModpackCreateFragment.class, ModpackCreateFragment.TAG, null));
        view.findViewById(R.id.modded_profile_quilt).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), QuiltInstallFragment.class, QuiltInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_ornithe).setOnClickListener(v ->
                Tools.swapFragment(requireActivity(), OrnitheInstallFragment.class, OrnitheInstallFragment.TAG, null));
        view.findViewById(R.id.modded_profile_bta).setOnClickListener((v)->
                Tools.swapFragment(requireActivity(), BTAInstallFragment.class, BTAInstallFragment.TAG, null));
    }

    private static void configureGrid(@Nullable GridLayout grid, boolean allowThirdColumn) {
        if (grid == null) return;
        Context context = grid.getContext();
        Configuration config = grid.getResources().getConfiguration();
        int columns = allowThirdColumn && config.screenWidthDp >= 600 * Math.max(1f, config.fontScale) ? 3 : 2;
        grid.setColumnCount(columns);
        boolean compact = (config.screenWidthDp - 26) / columns < 184;
        int padding = LauncherUi.dp(context, compact ? 8 : 12);
        int iconSize = LauncherUi.dp(context, compact ? 20 : 24);
        for (int i = 0; i < grid.getChildCount(); i++) {
            TextView option = (TextView) grid.getChildAt(i);
            Drawable icon = option.getCompoundDrawablesRelative()[0];
            if (icon != null) icon.setBounds(0, 0, iconSize, iconSize);
            Drawable arrow = compact ? null : LauncherUi.icon(
                    context, R.drawable.bui_chevron_right, 15, LauncherUi.MUTED);
            option.setCompoundDrawablesRelative(icon, null, arrow, null);
            option.setCompoundDrawablePadding(LauncherUi.dp(context, compact ? 6 : 9));
            option.setPaddingRelative(padding, 0, padding, 0);
            option.setMinHeight(LauncherUi.dp(context, 48));
            option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            option.setTextColor(Color.WHITE);
            option.setMaxLines(1);
            option.setEllipsize(TextUtils.TruncateAt.END);
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    option, 10, 14, 1, TypedValue.COMPLEX_UNIT_SP);
        }
    }
}
