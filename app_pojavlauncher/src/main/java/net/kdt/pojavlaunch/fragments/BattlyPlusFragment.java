package net.kdt.pojavlaunch.fragments;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyPlusCloud;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.BattlyPlayBilling;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.util.List;

public class BattlyPlusFragment extends Fragment {
    public static final String TAG = "BattlyPlusFragment";

    private static final int GOLD = 0xFFFFDE63;
    private static final int SKY = 0xFF85CDFF;
    private static final int LILAC = 0xFFC6AEFF;
    private static final int PINK = 0xFFFFAABD;
    private boolean plus;
    private boolean hasBattlyAccount;

    private ActivityResultLauncher<Intent> mDriveSignInLauncher;

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle state) {
        int layout = getParentFragment() instanceof SettingsHubFragment
                ? R.layout.settings_battly_plus : R.layout.fragment_battly_plus;
        return inflater.inflate(layout, container, false);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mDriveSignInLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() != Activity.RESULT_OK) {
                        showActionResult(false, getString(R.string.battly_plus_drive_login_cancelled));
                        return;
                    }
                    try {
                        GoogleSignInAccount account = GoogleSignIn
                                .getSignedInAccountFromIntent(result.getData())
                                .getResult(ApiException.class);
                        uploadDriveBackup(account);
                    } catch (ApiException e) {
                        showActionResult(false, getString(R.string.battly_plus_drive_account_required));
                    }
                });
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        if (!(getParentFragment() instanceof SettingsHubFragment)) {
            ImageView cover = view.findViewById(R.id.bui_action_cover);
            com.bumptech.glide.Glide.with(this).load(R.drawable.bg_battly_custom_04).centerCrop().into(cover);
            SpannableString brand = new SpannableString(getString(R.string.battly_plus_title));
            int accent = brand.toString().lastIndexOf('+');
            if (accent >= 0) brand.setSpan(new ForegroundColorSpan(GOLD), accent, accent + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            view.<TextView>findViewById(R.id.plus_brand).setText(brand);
            view.findViewById(R.id.plus_status).setBackground(LauncherUi.shape(requireContext(), 0xEB122C28, 0, 6));
        }
        TextView primary = view.findViewById(R.id.plus_primary);
        primary.setBackground(LauncherUi.shape(requireContext(), GOLD, 0, 8));
        primary.setOnClickListener(v -> openMembership());

        MinecraftAccount account = PojavProfile.serviceProfile(requireContext());
        hasBattlyAccount = account != null && account.isBattly();
        bindContent(view, BattlyPlusManager.isPlus(requireContext(), account));
        if (hasBattlyAccount) {
            BattlyPlusManager.refreshAsync(requireContext(), active -> {
                if (getView() == view && active != plus) bindContent(view, active);
            });
        }
    }

    private void openMembership() {
        if (!hasBattlyAccount) {
            Tools.swapFragment(requireActivity(), BattlyLoginFragment.class, BattlyLoginFragment.TAG, null);
        } else if (BattlyPlayBilling.supported()) {
            View panel = getView();
            BattlyPlayBilling.open(requireActivity(), () -> {
                if (panel != null && getView() == panel) {
                    bindContent(panel, BattlyPlusManager.isPlus(requireContext()));
                }
            });
        } else if (plus) {
            openBackgroundSettings();
        }
    }

    private void bindContent(View view, boolean active) {
        plus = active;
        view.findViewById(R.id.plus_status).setVisibility(plus ? View.VISIBLE : View.GONE);
        TextView primary = view.findViewById(R.id.plus_primary);
        primary.setVisibility(!hasBattlyAccount || BattlyPlayBilling.supported() || plus ? View.VISIBLE : View.GONE);
        if (!hasBattlyAccount) primary.setText(R.string.battly_login_button);
        else if (!BattlyPlayBilling.supported()) primary.setText(R.string.battly_plus_cta_backgrounds);
        else primary.setText(plus ? R.string.battly_play_membership : R.string.battly_play_subscribe);

        LinearLayout list = view.findViewById(R.id.bui_action_cards);
        list.removeAllViews();
        String worlds = getString(R.string.battly_play_invites) + "  \u00b7  "
                + getString(R.string.battly_play_rooms) + "  \u00b7  " + getString(R.string.battly_plus_worlds_priority);
        perk(list, R.drawable.bui_globe, LauncherUi.MINT, R.string.bui_worlds, worlds,
                () -> Tools.swapFragment(requireActivity(), BattlyWorldsFragment.class, BattlyWorldsFragment.TAG, null));
        perk(list, R.drawable.bui_cloud_upload, SKY, R.string.battly_plus_action_cloud_sync,
                getString(R.string.battly_plus_action_cloud_sync_desc), this::runCloudSync);
        perk(list, R.drawable.bui_cloud_download, SKY, R.string.battly_plus_action_cloud_restore,
                getString(R.string.battly_plus_action_cloud_restore_desc), this::restoreCloudSync);
        perk(list, R.drawable.bui_zap, GOLD, R.string.battly_plus_action_boost,
                getString(R.string.battly_plus_action_boost_desc), this::applyBoost);
        perk(list, R.drawable.bui_shirt, PINK, R.string.battly_play_capes,
                getString(R.string.battly_capes_description),
                () -> Tools.swapFragment(requireActivity(), BattlySkinManagerFragment.class, BattlySkinManagerFragment.TAG, null));
        perk(list, R.drawable.bui_palette, LILAC, R.string.battly_plus_feature_backgrounds_title,
                getString(R.string.battly_plus_feature_backgrounds_desc), this::openBackgroundSettings);
        perk(list, R.drawable.bui_hard_drive, LauncherUi.MINT, R.string.battly_plus_feature_backups_title,
                getString(R.string.battly_plus_feature_backups_desc), this::runBackups);
        perk(list, R.drawable.bui_share_2, SKY, R.string.battly_plus_feature_shared_installs_title,
                getString(R.string.battly_plus_feature_shared_installs_desc), this::shareInstallation);
        perk(list, R.drawable.bui_refresh_cw, LILAC, R.string.battly_plus_feature_mod_updates_title,
                getString(R.string.battly_plus_feature_mod_updates_desc), this::checkModUpdates);
        perk(list, R.drawable.bui_wand_sparkles, PINK, R.string.battly_plus_feature_app_icons_title,
                getString(R.string.battly_plus_feature_app_icons_desc), this::openIconSettings);
        perk(list, R.drawable.bui_download, GOLD, R.string.battly_plus_feature_queue_title,
                getString(R.string.battly_plus_feature_queue_desc_plus), null);
    }

    private void perk(LinearLayout list, int icon, int tint, int name, String detail,
                      @Nullable Runnable action) {
        View row = getLayoutInflater().inflate(R.layout.row_battly_plus, list, false);
        ImageView image = row.findViewById(R.id.perk_icon);
        image.setImageResource(icon);
        image.setColorFilter(tint);
        image.setBackground(LauncherUi.shape(requireContext(), (tint & 0x00FFFFFF) | 0x1C000000, 0, 8));
        row.<TextView>findViewById(R.id.perk_name).setText(name);
        row.<TextView>findViewById(R.id.perk_detail).setText(detail);
        if (plus && action != null) {
            row.setBackground(LauncherUi.shape(requireContext(), 0, 0, 6));
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                if (BattlyPlusManager.isPlus(requireContext())) action.run();
                else bindContent(requireView(), false);
            });
            LauncherMotion.press(row);
        } else {
            row.findViewById(R.id.perk_next).setVisibility(View.GONE);
        }
        list.addView(row);
    }

    private void openBackgroundSettings() {
        SettingsHubFragment.openAppearance(requireActivity());
    }

    private void openIconSettings() {
        if (getParentFragment() instanceof SettingsHubFragment) {
            ((SettingsHubFragment) getParentFragment()).openIcons();
            return;
        }
        Tools.swapFragment(requireActivity(), BattlyIconSettingsFragment.class,
                BattlyIconSettingsFragment.TAG, null);
    }

    private void runCloudSync() {
        BattlyPlusCloud.syncNow(requireContext(), this::showActionResult);
    }

    private void restoreCloudSync() {
        BattlyPlusCloud.restoreLatestSync(requireContext(), this::showActionResult);
    }

    private void runBackups() {
        if (!BattlyPlusManager.isPlus(requireContext())) {
            showActionResult(false, getString(R.string.battly_plus_required));
            return;
        }
        Scope driveScope = new Scope(BattlyPlusCloud.DRIVE_FILE_SCOPE);
        GoogleSignInAccount account = GoogleSignIn.getLastSignedInAccount(requireContext());
        if (account != null && GoogleSignIn.hasPermissions(account, driveScope)) {
            uploadDriveBackup(account);
            return;
        }
        GoogleSignInOptions options = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestEmail()
                .requestScopes(driveScope)
                .build();
        mDriveSignInLauncher.launch(GoogleSignIn.getClient(requireContext(), options).getSignInIntent());
    }

    private void uploadDriveBackup(GoogleSignInAccount account) {
        showActionResult(true, getString(R.string.battly_plus_drive_backup_started));
        BattlyPlusCloud.uploadAllWorldsToGoogleDrive(requireContext(), account, this::showActionResult);
    }

    private void shareInstallation() {
        selectProfile(R.string.battly_plus_select_install_profile_title, profile ->
                BattlyPlusCloud.shareCurrentInstallation(requireContext(), profile, (ok, message) -> {
                    showActionResult(ok, message);
                    if (ok && isResumed()) {
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("text/plain");
                        intent.putExtra(Intent.EXTRA_TEXT, message);
                        startActivity(Intent.createChooser(intent, getString(R.string.battly_plus_share_installation)));
                    }
                }));
    }

    private void checkModUpdates() {
        selectProfile(R.string.battly_plus_select_mod_profile_title,
                profile -> BattlyPlusCloud.checkModUpdates(requireContext(), profile, this::showActionResult));
    }

    private void applyBoost() {
        BattlyPlusCloud.applyBattlyBoost(requireContext(), this::showActionResult);
    }

    private void showActionResult(boolean ok, String message) {
        if (!isAdded() || getView() == null) {
            return;
        }
        Toast.makeText(requireContext(), message, ok ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
    }

    private void selectProfile(int titleRes, ProfileConsumer consumer) {
        List<MinecraftProfile> profiles = BattlyPlusCloud.getAvailableProfiles();
        if (profiles.size() <= 1) {
            consumer.accept(profiles.isEmpty() ? null : profiles.get(0));
            return;
        }
        String[] labels = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            MinecraftProfile profile = profiles.get(i);
            labels[i] = getString(R.string.battly_plus_profile_option,
                    profile.name == null || profile.name.trim().isEmpty()
                            ? getString(R.string.launcher_version_unknown) : profile.name,
                    profile.lastVersionId == null || profile.lastVersionId.trim().isEmpty()
                            ? getString(R.string.launcher_version_unknown) : profile.lastVersionId);
        }
        AlertDialog dialog = Tools.createStyledDialogBuilder(requireContext())
                .setTitle(titleRes)
                .setItems(labels, (d, which) -> consumer.accept(profiles.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.show();
        Tools.styleDialog(dialog);
    }

    private interface ProfileConsumer {
        void accept(@Nullable MinecraftProfile profile);
    }
}
