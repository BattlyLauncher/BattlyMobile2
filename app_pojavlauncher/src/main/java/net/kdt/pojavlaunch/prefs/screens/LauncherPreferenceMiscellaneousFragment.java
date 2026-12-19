package net.kdt.pojavlaunch.prefs.screens;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.preference.Preference;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.TestStorageActivity;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.onboarding.OnboardingActivity;
import net.kdt.pojavlaunch.utils.GLInfoUtils;

public class LauncherPreferenceMiscellaneousFragment extends LauncherPreferenceFragment {
    @Override
    public void onCreatePreferences(Bundle b, String str) {
        addPreferencesFromResource(R.xml.pref_misc);
        Preference driverPreference = requirePreference("zinkPreferSystemDriver");
        PackageManager packageManager = driverPreference.getContext().getPackageManager();
        boolean supportsTurnip = Tools.checkVulkanSupport(packageManager) && GLInfoUtils.getGlInfo().isAdreno();
        driverPreference.setVisible(supportsTurnip);
        setupNotificationRequestPreference();
        requirePreference("show_onboarding_again").setOnPreferenceClickListener(pref -> {
            startActivity(new Intent(requireContext(), OnboardingActivity.class));
            return true;
        });
        requirePreference("force_english").setOnPreferenceChangeListener((pref, value) -> {
            Tools.createStyledDialogBuilder(requireContext())
                    .setTitle(Boolean.TRUE.equals(value) ? R.string.preference_force_english_title
                            : R.string.app_short_name)
                    .setMessage(R.string.battly_language_restart)
                    .setNegativeButton(R.string.global_later, null)
                    .setPositiveButton(R.string.global_restart, (dialog, which) -> {
                        if (!isAdded()) return;
                        // Reload preferences through the entry activity without replaying the launch trailer.
                        startActivity(new Intent(requireContext(), TestStorageActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    }).show();
            return true;
        });
    }

    private void setupNotificationRequestPreference() {
        Preference mRequestNotificationPermissionPreference = requirePreference("notification_permission_request");
        Preference mMicrophonePermissionPreference = requirePreference("microphone_permission_request");
        Activity activity = getActivity();
        if (activity instanceof LauncherActivity) {
            LauncherActivity launcherActivity = (LauncherActivity) activity;
            mRequestNotificationPermissionPreference.setVisible(!launcherActivity.checkForNotificationPermission());
            mRequestNotificationPermissionPreference.setOnPreferenceClickListener(preference -> {
                launcherActivity
                        .askForNotificationPermission(() -> mRequestNotificationPermissionPreference.setVisible(false));
                return true;
            });
            mMicrophonePermissionPreference.setVisible(!launcherActivity.checkForMicrophonePermission());
            mMicrophonePermissionPreference.setOnPreferenceClickListener(preference -> {
                launcherActivity.askForMicrophonePermission(() -> mMicrophonePermissionPreference.setVisible(false));
                return true;
            });
        } else {
            mRequestNotificationPermissionPreference.setVisible(false);
            mMicrophonePermissionPreference.setVisible(false);
        }
    }
}
