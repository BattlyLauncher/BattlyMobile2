package net.kdt.pojavlaunch.fragments;

import android.content.ActivityNotFoundException;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.LauncherUi;

public class CreditsFragment extends Fragment {
    public static final String TAG = "CreditsFragment";

    public CreditsFragment() {
        super(R.layout.dialog_credits);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        TextView version = view.findViewById(R.id.credits_version);
        version.setText(getString(R.string.credits_version_dynamic, BuildConfig.VERSION_NAME));
        link(view.findViewById(R.id.credits_home), Tools.URL_HOME);
        link(view.findViewById(R.id.credits_license), "https://www.gnu.org/licenses/gpl-3.0.html");

        GridLayout projects = view.findViewById(R.id.credits_projects);
        Configuration config = getResources().getConfiguration();
        float panelWidth = getParentFragment() instanceof SettingsHubFragment
                ? config.screenWidthDp * 0.77f - 32 : config.screenWidthDp;
        projects.setColumnCount(panelWidth >= 500 * Math.max(1f, config.fontScale) ? 2 : 1);
        contributor(projects, R.drawable.bui_layers, 0xFFC6AEFF, "AngelAuraMC",
                R.string.settings_credits_amethyst, "https://github.com/AngelAuraMC/Amethyst-Android");
        contributor(projects, R.drawable.bui_cpu, 0xFF85CDFF, "PojavLauncherTeam",
                R.string.settings_credits_pojav, "https://github.com/PojavLauncherTeam/PojavLauncher");
        contributor(projects, R.drawable.bui_users_round, LauncherUi.MINT, "Tran Khanh Duy",
                R.string.credits_pojav_founder, "https://github.com/khanhduytran0");
        contributor(projects, R.drawable.bui_heart, 0xFFFFAABD, "Boardwalk",
                R.string.settings_credits_boardwalk, "https://github.com/zhuowei/Boardwalk");
    }

    private void contributor(GridLayout projects, int icon, int tint, String name, int role, String url) {
        View row = getLayoutInflater().inflate(R.layout.row_settings_credit, projects, false);
        ImageView image = row.findViewById(R.id.credit_icon);
        image.setImageResource(icon);
        image.setColorFilter(tint);
        image.setBackground(LauncherUi.shape(requireContext(), (tint & 0x00FFFFFF) | 0x1C000000, 0, 8));
        row.<TextView>findViewById(R.id.credit_name).setText(name);
        row.<TextView>findViewById(R.id.credit_role).setText(role);
        link(row, url);
        projects.addView(row);
    }

    private void link(View row, String url) {
        row.setOnClickListener(v -> {
            try {
                Tools.openURL(requireActivity(), url);
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(requireContext(), getString(R.string.settings_credits_link_failed, url),
                        Toast.LENGTH_LONG).show();
            }
        });
    }
}
