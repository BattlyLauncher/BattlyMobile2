package net.kdt.pojavlaunch.fragments;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.horizon.HorizonInstance;
import net.kdt.pojavlaunch.horizon.HorizonRuntime;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

public final class HorizonInstallFragment extends Fragment {
    public static final String TAG = "HorizonInstallFragment";

    public HorizonInstallFragment() { super(R.layout.fragment_vanilla_install); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        TextView version = view.findViewById(R.id.vanilla_selected_version);
        EditText name = view.findViewById(R.id.vanilla_profile_name);
        version.setText(R.string.horizon_version);
        name.setText(R.string.horizon_version);
        view.findViewById(R.id.vanilla_version_selector).setOnClickListener(v ->
                Tools.createStyledDialogBuilder(requireActivity()).setTitle(R.string.horizon_title)
                        .setSingleChoiceItems(new String[]{HorizonInstance.VERSION}, 0,
                                (dialog, which) -> dialog.dismiss()).setPositiveButton(android.R.string.ok, null).show());
        view.findViewById(R.id.vanilla_create_button).setOnClickListener(v -> {
            if (!HorizonRuntime.isAvailable(requireContext())) {
                Toast.makeText(requireContext(), R.string.horizon_unavailable, Toast.LENGTH_LONG).show();
                return;
            }
            Tools.createStyledDialogBuilder(requireActivity()).setTitle(R.string.horizon_title)
                    .setMessage(R.string.horizon_compatibility)
                    .setPositiveButton(R.string.vanilla_install_create, (dialog, which) -> {
                        if (!isAdded() || getActivity() == null) return;
                        LauncherProfiles.load();
                        String key = LauncherProfiles.getFreeProfileKey();
                        MinecraftProfile profile = MinecraftProfile.createTemplate();
                        profile.name = name.getText().toString().trim();
                        if (profile.name.isEmpty()) profile.name = "Horizon " + HorizonInstance.VERSION;
                        profile.lastVersionId = HorizonInstance.VERSION;
                        profile.loaderName = HorizonInstance.LOADER;
                        profile.icon = HorizonInstance.LOADER;
                        profile.loaderVersion = "0.7.7";
                        profile.gameDir = HorizonInstance.directory(requireContext().getFilesDir(), key).getAbsolutePath();
                        LauncherProfiles.putNewProfile(key, profile);
                        LauncherProfiles.write();
                        ExtraCore.setValue(ExtraConstants.REFRESH_VERSION_SPINNER, key);
                        HorizonRuntime.install(requireActivity(), profile);
                        Tools.backToMainMenu(requireActivity());
                    }).setNegativeButton(android.R.string.cancel, null).show();
        });
    }
}
