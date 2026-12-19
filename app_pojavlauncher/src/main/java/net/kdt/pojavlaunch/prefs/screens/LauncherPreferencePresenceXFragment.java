package net.kdt.pojavlaunch.prefs.screens;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;
import androidx.preference.SwitchPreferenceCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.presencex.PresenceX;

public class LauncherPreferencePresenceXFragment extends LauncherPreferenceFragment {
    private Preference status, open;
    private SwitchPreferenceCompat enabled, worlds, servers;
    private boolean linked, installed;
    private int generation;

    private final ActivityResultLauncher<Intent> link = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    PresenceX.preference(requireContext(), "enabled", true);
                }
                // onResume reads the settings after the result has been delivered.
                if (isResumed()) refresh();
            });

    @Override public void onCreatePreferences(Bundle saved, String root) {
        setPreferencesFromResource(R.xml.pref_presencex, root);
        status = new Preference(requireContext()) {
            @Override public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
                super.onBindViewHolder(holder);
                TextView action = (TextView) holder.findViewById(R.id.presencex_action);
                action.setText(!installed ? R.string.presencex_install :
                        linked ? R.string.presencex_unlink : R.string.presencex_link);
                action.setVisibility(isEnabled() ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
                TextView summary = (TextView) holder.findViewById(android.R.id.summary);
                summary.setMaxLines(Integer.MAX_VALUE);
            }
        };
        status.setKey("presencex_link");
        status.setOrder(-1);
        status.setTitle(R.string.presencex_intro_title);
        status.setIcon(R.drawable.ic_presencex_discord);
        status.setWidgetLayoutResource(R.layout.preference_presencex_action);
        status.setOnPreferenceClickListener(p -> {
            if (linked) confirmUnlink();
            else openCompanion(true);
            return true;
        });
        getPreferenceScreen().addPreference(status);

        enabled = toggle("enabled");
        worlds = toggle("world");
        servers = toggle("server");
        open = findPreference("presencex_open");
        open.setVisible(false);
        open.setOnPreferenceClickListener(p -> {
            openCompanion(false);
            return true;
        });
        setControlsEnabled(false);
    }

    private SwitchPreferenceCompat toggle(String key) {
        SwitchPreferenceCompat pref = findPreference("presencex_" + key);
        pref.setOnPreferenceChangeListener((p, value) -> {
            PresenceX.preference(requireContext(), key, (Boolean) value);
            return true;
        });
        return pref;
    }

    private void openCompanion(boolean requestLink) {
        try {
            if (!installed) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://presencex.tecnobros.es")));
            } else if (requestLink) {
                link.launch(new Intent().setComponent(new ComponentName(
                        PresenceX.PACKAGE, "com.tecnobros.tecnorpc.BattlyLinkActivity")));
            } else {
                Intent launch = requireContext().getPackageManager().getLaunchIntentForPackage(PresenceX.PACKAGE);
                if (launch != null) startActivity(launch);
                else refresh();
            }
        } catch (RuntimeException e) {
            status.setSummary(R.string.presencex_unavailable);
        }
    }

    private void confirmUnlink() {
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(requireContext())
                .setTitle(R.string.presencex_unlink)
                .setMessage(R.string.presencex_unlink_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.presencex_unlink, (dialog, which) -> {
                    if (!isResumed()) return;
                    setControlsEnabled(false);
                    PresenceX.unlink(requireContext(), this::refresh);
                }));
    }

    private void setControlsEnabled(boolean ready) {
        status.setEnabled(ready);
        enabled.setEnabled(ready && linked);
        worlds.setEnabled(ready && linked);
        servers.setEnabled(ready && linked);
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!isResumed()) return;
        int request = ++generation;
        setControlsEnabled(false);
        PresenceX.loadSettings(requireContext(), state -> {
            if (!isResumed() || request != generation || getView() == null) return;
            installed = state.getBoolean("installed");
            linked = state.getBoolean("linked");
            status.setSummary(!installed ? R.string.presencex_description :
                    !state.getBoolean("available") ? R.string.presencex_unavailable :
                    !linked ? R.string.presencex_not_linked :
                    state.getBoolean("error") ? R.string.presencex_publish_error : R.string.presencex_linked);
            open.setVisible(installed);
            enabled.setChecked(state.getBoolean("enabled"));
            worlds.setChecked(state.getBoolean("world"));
            servers.setChecked(state.getBoolean("server"));
            setControlsEnabled(true);
        });
    }
}
