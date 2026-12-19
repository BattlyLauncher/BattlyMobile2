package net.kdt.pojavlaunch;

import static net.kdt.pojavlaunch.Tools.hasNoOnlineProfileDialog;

import android.Manifest;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.Surface;
import android.view.TextureView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentContainerView;
import androidx.fragment.app.FragmentManager;

import com.kdt.mcgui.ProgressLayout;
import com.kdt.mcgui.mcAccountSpinner;

import net.kdt.pojavlaunch.contracts.OpenDocumentWithExtension;
import net.kdt.pojavlaunch.analytics.Telemetry;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInvites;
import net.kdt.pojavlaunch.battlyworlds.BattlyWorldsInviteLink;
import net.kdt.pojavlaunch.battlysocial.BattlySocialManager;
import net.kdt.pojavlaunch.battlysocial.BattlySocialNotifications;
import net.kdt.pojavlaunch.battlysocial.BattlyUsageStatsManager;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.extra.ExtraListener;
import net.kdt.pojavlaunch.fragments.*;
import net.kdt.pojavlaunch.lifecycle.ContextAwareDoneListener;
import net.kdt.pojavlaunch.lifecycle.ContextExecutor;
import net.kdt.pojavlaunch.modloaders.modpacks.ModloaderInstallTracker;
import net.kdt.pojavlaunch.modloaders.modpacks.api.CommonApi;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModLoader;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackInstaller;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackRepair;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.modloaders.modpacks.api.NotificationDownloadListener;
import net.kdt.pojavlaunch.modloaders.modpacks.api.InstallProgressDialogController;
import net.kdt.pojavlaunch.modloaders.SmartJarInstaller;
import net.kdt.pojavlaunch.modloaders.modpacks.imagecache.IconCacheJanitor;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceControlFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceExperimentalFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceJavaFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceMiscellaneousFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceRendererSettingsFragment;
import net.kdt.pojavlaunch.prefs.screens.LauncherPreferenceVideoFragment;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;
import net.kdt.pojavlaunch.services.ProgressServiceKeeper;
import net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader;
import net.kdt.pojavlaunch.tasks.AsyncVersionList;
import net.kdt.pojavlaunch.tasks.MinecraftDownloader;
import net.kdt.pojavlaunch.utils.BattlyBackgrounds;
import net.kdt.pojavlaunch.utils.BattlyInAppMessaging;
import net.kdt.pojavlaunch.utils.BattlyPlusCloud;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.BattlyPlusWelcomeDialog;
import net.kdt.pojavlaunch.utils.BattlyUpdateVideoDialog;
import net.kdt.pojavlaunch.utils.DateUtils;
import net.kdt.pojavlaunch.utils.JavaRuntimeInstallDialog;
import net.kdt.pojavlaunch.utils.CrashAnalysisEngine;
import net.kdt.pojavlaunch.utils.GameSessionExitClassifier;
import net.kdt.pojavlaunch.utils.ModConflictDetector;
import net.kdt.pojavlaunch.fragments.ModCompatibilityFragment;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import net.kdt.pojavlaunch.utils.NotificationUtils;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.LauncherIntro;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.PromotedServersManager;
import net.kdt.pojavlaunch.utils.BattlyOfflineMode;
import net.kdt.pojavlaunch.utils.CreatorCampaign;
import net.kdt.pojavlaunch.utils.StartupNoticeDialog;
import net.kdt.pojavlaunch.utils.StartupNotices;
import net.kdt.pojavlaunch.utils.ModArchiveValidation;
import net.kdt.pojavlaunch.utils.PhysicsModSupport;
import net.kdt.pojavlaunch.utils.VersionInstallState;
import net.kdt.pojavlaunch.onboarding.OnboardingActivity;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.util.Locale;

public class LauncherActivity extends BaseActivity {
    public static final String SETTING_FRAGMENT_TAG = "SETTINGS_FRAGMENT";
    public static final String EXTRA_GAME_EXIT_CODE = "net.kdt.pojavlaunch.extra.GAME_EXIT_CODE";
    public static final String EXTRA_GAME_EXIT_DETAILS = "net.kdt.pojavlaunch.extra.GAME_EXIT_DETAILS";
    private static final String EXTRA_GAME_SESSION_CONSUMED = "net.kdt.pojavlaunch.extra.GAME_SESSION_CONSUMED";
    private static final String GAME_SESSION_PREFS = "battly_game_session";
    private static final String GAME_SESSION_ACTIVE = "active";
    private static final String GAME_SESSION_VERSION = "version";
    private static final String GAME_SESSION_LOG_OFFSET = "log_offset";

    public final ActivityResultLauncher<Object> modInstallerLauncher = registerForActivityResult(
            new OpenDocumentWithExtension("jar"), (data) -> {
                if (data != null)
                    SmartJarInstaller.install(this, data);
            });
    public final ActivityResultLauncher<Object> modpackImportLauncher = registerForActivityResult(
            new OpenDocumentWithExtension(new String[] { "zip", "mrpack" }), (data) -> {
                if (data != null) {
                    boolean plusQueue = BattlyPlusCloud.canUsePremiumQueue(this);
                    InstallProgressDialogController blocker = plusQueue
                            ? null
                            : InstallProgressDialogController.show(this, true);
                    ProgressLayout.setProgress(ProgressLayout.INSTALL_MODPACK, 0,
                            R.string.modpack_import_preparing);
                    PojavApplication.sExecutorService.execute(() -> {
                        try {
                            ModLoader loaderInfo = new CommonApi(getString(R.string.curseforge_api_key))
                                    .importModpack(this, data);
                            if (loaderInfo == null)
                                return;
                            loaderInfo.getDownloadTask(this, new NotificationDownloadListener(this, loaderInfo)).run();
                            runOnUiThread(() -> {
                                refreshHomeProfileUi();
                                Toast.makeText(this, R.string.modpack_import_created, Toast.LENGTH_LONG).show();
                            });
                        } catch (IOException e) {
                            Tools.showErrorRemote(this, R.string.modpack_install_download_failed, e);
                        } catch (IllegalArgumentException e) {
                            Tools.showError(this, R.string.not_modpack_file, e);
                        } catch (NoSuchAlgorithmException e) {
                            // Should literally never happen because SHA-1 is required Java spec
                            throw new RuntimeException(e);
                        } finally {
                            ProgressLayout.clearProgress(ProgressLayout.INSTALL_MODPACK);
                            if (blocker != null) {
                                blocker.dismiss();
                            }
                        }
                    });
                }
            });

    private mcAccountSpinner mAccountSpinner;
    private boolean mAccessLaunchPending;
    private boolean mModLaunchCheckPending;
    private FragmentContainerView mFragmentView;
    private ImageView mLauncherBackground;
    private ImageView mLauncherBackgroundNext;
    private TextureView mLauncherBackgroundVideo;
    private MediaPlayer mLauncherBackgroundPlayer;
    private ImageButton mSettingsButton;
    private ProgressLayout mProgressLayout;
    private View mLauncherHeader;
    private View mLauncherOverlay;
    private View mLauncherScrim;
    private View mBrandBlock;
    private View mTopActions;
    private View mPanelNavigation;
    private ImageButton mBackButton;
    private ImageButton mHomeButton;
    private TextView mPanelTitle;
    private ProgressServiceKeeper mProgressServiceKeeper;
    private ModloaderInstallTracker mInstallTracker;
    private NotificationManager mNotificationManager;
    private final Handler mBackgroundAnimationHandler = new Handler(Looper.getMainLooper());
    private final Handler mStartupPromptHandler = new Handler(Looper.getMainLooper());
    private Runnable mBackgroundAnimationRunnable;
    private int mAnimatedBackgroundIndex;
    private boolean mStartupPromptChainStarted;
    private boolean mNoticePending, mStartupPromptsFinished;
    private int mNoticeRequest;
    private StartupNoticeDialog mStartupNotice;
    private boolean mActivityDestroyed;
    private boolean mLauncherStartupInitialized;
    private boolean mGameExitInfoShown;
    private int mGameExitGeneration;
    private Runnable mPendingExitReport;
    private BroadcastReceiver mBattlyWorldsInviteReceiver;
    private android.app.Dialog mWorldsLinkDialog;
    private String mPendingWorldsLinkCode;
    private static final String STATE_WELCOME_OPEN = "battly.welcome.open";
    private boolean mWelcomeOpen;
    private final ActivityResultLauncher<Intent> mWelcomeLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                mWelcomeOpen = false;
                if (result.getResultCode() == RESULT_OK) continueLauncherStartupAfterTrailer();
                else finish();
            });
    private BroadcastReceiver mBattlyInAppReceiver;

    /* Allows to switch from one button "type" to another */
    private final FragmentManager.FragmentLifecycleCallbacks mFragmentCallbackListener = new FragmentManager.FragmentLifecycleCallbacks() {
        @Override
        public void onFragmentViewCreated(@NonNull FragmentManager fm, @NonNull Fragment fragment,
                                          @NonNull View view, Bundle state) {
            if (fragment.getId() == R.id.container_fragment && !(fragment instanceof BattlyPlusWelcomeFragment)) {
                LauncherMotion.enter(view);
            }
        }

        @Override
        public void onFragmentResumed(@NonNull FragmentManager fm, @NonNull Fragment f) {
            if (fm == getSupportFragmentManager()) updateLauncherChrome(f);
        }
    };

    /* Listener for the back button in settings */
    private final ExtraListener<String> mBackPreferenceListener = (key, value) -> {
        if (value.equals("true"))
            onBackPressed();
        return false;
    };

    /* Listener for the auth method selection screen */
    private final ExtraListener<Boolean> mSelectAuthMethod = (key, value) -> {
        Fragment fragment = getSupportFragmentManager().findFragmentById(mFragmentView.getId());
        if (!hasNavigation(fragment)) return false;
        Tools.swapFragment(this, SelectAuthFragment.class, SelectAuthFragment.TAG, null);
        return false;
    };

    private boolean hasNavigation(Fragment fragment) {
        return fragment instanceof MainMenuFragment || fragment instanceof LibraryCenterFragment
                || fragment instanceof SettingsHubFragment || fragment instanceof LauncherNewsFragment
                || fragment instanceof ControlHubFragment || fragment instanceof InstanceManagerFragment
                || fragment instanceof BattlySocialFragment;
    }

    private void openTab(Class<? extends Fragment> type, String tag) {
        FragmentManager fm = getSupportFragmentManager();
        if (fm.isStateSaved() || type.isInstance(fm.findFragmentById(R.id.container_fragment))) return;
        Tools.backToMainMenu(this);
        if (type != MainMenuFragment.class) Tools.swapFragment(this, type, tag, null);
    }

    private final ExtraListener<Boolean> mLaunchGameListener = (key, value) -> {
        if (mProgressLayout.hasProcesses()) {
            Toast.makeText(this, R.string.tasks_ongoing, Toast.LENGTH_LONG).show();
            resetLaunchGameUi();
            return false;
        }

        String selectedProfile = LauncherPreferences.DEFAULT_PREF
                .getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        boolean pendingWorlds = BattlyWorldsInvites.hasPendingLaunchVersion();
        MinecraftProfile prof = LauncherProfiles.mainProfileJson == null
                ? null : LauncherProfiles.mainProfileJson.profiles.get(selectedProfile);
        if (!pendingWorlds && (prof == null || prof.lastVersionId == null || "Unknown".equals(prof.lastVersionId))) {
            Toast.makeText(this, R.string.error_no_version, Toast.LENGTH_LONG).show();
            resetLaunchGameUi();
            return false;
        }

        if (mAccountSpinner.getSelectedAccount() == null) {
            Toast.makeText(this, R.string.no_saved_accounts, Toast.LENGTH_LONG).show();
            ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true);
            resetLaunchGameUi();
            return false;
        }
        if (!pendingWorlds && net.kdt.pojavlaunch.horizon.HorizonRuntime.isHorizon(prof)) {
            if (mAccessLaunchPending) return false;
            mAccessLaunchPending = true;
            String nativePlayerName = mAccountSpinner.getSelectedAccount().username;
            net.kdt.pojavlaunch.utils.BattlyAccessManager.guard(this, () -> {
                mAccessLaunchPending = false;
                Telemetry.logLaunchRequested(selectedProfile, "Horizon " + prof.lastVersionId);
                net.kdt.pojavlaunch.horizon.HorizonRuntime.launch(this, prof, nativePlayerName);
                resetLaunchGameUi();
            }, () -> {
                mAccessLaunchPending = false;
                resetLaunchGameUi();
            });
            return false;
        }
        if (!JavaRuntimeInstallDialog.isJava8Ready()) {
            resetLaunchGameUi();
            JavaRuntimeInstallDialog.ensureJava8(this,
                    () -> ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true));
            return false;
        }
        BattlyWorldsInvites.GuestLaunch guest = BattlyWorldsInvites.consumeGuestLaunch();
        String hostedVersionOverride = guest.version;
        String worldsGuest = Tools.isValidString(hostedVersionOverride) ? guest.contentId : null;
        String socialVersionOverride = BattlySocialManager.consumePendingLaunchVersion();
        String requestedVersionId = Tools.isValidString(hostedVersionOverride)
                ? hostedVersionOverride
                : Tools.isValidString(socialVersionOverride) ? socialVersionOverride
                : prof == null ? MinecraftProfile.LATEST_RELEASE : prof.lastVersionId;
        String normalizedVersionId = AsyncMinecraftDownloader.normalizeVersionId(requestedVersionId);
        JMinecraftVersionList.Version mcVersion = AsyncMinecraftDownloader.getListedVersion(normalizedVersionId);
        Telemetry.logLaunchRequested(selectedProfile, normalizedVersionId);

        // Do not load when is a modded version or older than minecraft 1.3 on demo
        // account
        if (mAccountSpinner.getSelectedAccount().isDemo()) {
            boolean isOlderThan13 = true;

            if (mcVersion != null) {
                try {
                    isOlderThan13 = DateUtils.dateBefore(DateUtils.parseReleaseDate(mcVersion.releaseTime), 2012, 6,
                            22);
                } catch (ParseException ignored) {
                }
            }

            if (isOlderThan13) {
                hasNoOnlineProfileDialog(this, getString(R.string.global_error),
                        getString(R.string.demo_versions_supported));
                resetLaunchGameUi();
                return false;
            }
        }

        if (mcVersion == null
                && Tools.isOnline(this)
                && !net.kdt.pojavlaunch.modloaders.ForgeInstallationValidator.canRestoreMetadata(
                        new File(Tools.DIR_HOME_VERSION), normalizedVersionId)
                && !VersionInstallState.hasLocalMetadata(
                        new File(Tools.DIR_HOME_VERSION), normalizedVersionId)) {
            new AsyncVersionList().getVersionList(versions -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (versions != null) {
                    ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, versions);
                }
                String refreshedVersionId =
                        AsyncMinecraftDownloader.normalizeVersionId(requestedVersionId);
                JMinecraftVersionList.Version refreshedVersion =
                        AsyncMinecraftDownloader.getListedVersion(refreshedVersionId);
                if (refreshedVersion == null) {
                    resetLaunchGameUi();
                    if (VersionInstallState.hasLocalMetadata(new File(Tools.DIR_HOME_VERSION), refreshedVersionId)) {
                        startMinecraftDownload(null, refreshedVersionId, worldsGuest);
                        return;
                    }
                    if (VersionInstallState.isLoaderVersion(refreshedVersionId)) {
                        if (isFinishing() || isDestroyed()) return;
                        Tools.createStyledDialogBuilder(this)
                                .setTitle(R.string.local_version_missing_title)
                                .setMessage(getString(R.string.local_version_missing_message, refreshedVersionId))
                                .setPositiveButton(R.string.local_version_missing_versions, (dialog, which) ->
                                        Tools.swapFragment(this, DownloadVersionSelectorFragment.class,
                                                DownloadVersionSelectorFragment.TAG, null))
                                .setNegativeButton(android.R.string.cancel, null).show();
                        return;
                    }
                    Tools.showErrorRemote(new IOException(
                            "Unable to find Minecraft version " + requestedVersionId
                                    + " in the version catalog"));
                    return;
                }
                startMinecraftDownload(refreshedVersion, refreshedVersionId, worldsGuest);
            }), !VersionInstallState.isLoaderVersion(normalizedVersionId));
            return false;
        }
        startMinecraftDownload(mcVersion, normalizedVersionId, worldsGuest);
        return false;
    };

    private void startMinecraftDownload(@Nullable JMinecraftVersionList.Version version,
                                        @NonNull String versionId) {
        startMinecraftDownload(version, versionId, null);
    }

    private void startMinecraftDownload(@Nullable JMinecraftVersionList.Version version,
                                        @NonNull String versionId, @Nullable String worldsGuest) {
        if (mModLaunchCheckPending || mAccessLaunchPending || isFinishing() || isDestroyed()) return;
        if (worldsGuest != null) {
            // The guest uses a different game directory; never inspect or modify the selected instance.
            startMinecraftDownloadUnchecked(version, versionId, worldsGuest);
            return;
        }
        MinecraftProfile profile = LauncherProfiles.getCurrentProfile();
        File gameDir = Tools.getGameDirPath(profile);
        mModLaunchCheckPending = true;
        PojavApplication.sExecutorService.execute(() -> {
            try {
                boolean vanilla = version != null && ModArchiveValidation
                        .isVanilla(version.mainClass, versionId, version.inheritsFrom);
                ModConflictDetector.Conflict network = vanilla ? null : ModConflictDetector.findKryptonE4mc(gameDir);
                boolean modded = version != null
                        ? ModArchiveValidation.usesMods(version.mainClass)
                        : VersionInstallState.isLoaderVersion(versionId);
                ModConflictDetector.Conflict rendering = network == null && modded
                        ? ModConflictDetector.findSodiumVulkanMod(gameDir) : null;
                String pluginVersion = network == null && rendering == null
                        ? resolvePluginMinecraftVersion(version, versionId) : versionId;
                ModpackRepair repair = new ModpackRepair(gameDir, pluginVersion, versionId,
                        version == null ? null : version.mainClass,
                        Architecture.getDeviceArchitecture() == Architecture.ARCH_ARM64,
                        Tools.physicsSupport(this));
                java.util.List<File> incompatible = !vanilla && network == null && rendering == null
                        ? Tools.getAndroidIncompatibleNativeMods(getApplicationContext(), pluginVersion, gameDir, repair::inspect)
                        : java.util.Collections.emptyList();
                boolean needsRepair = repair.prepare();
                runOnUiThread(() -> {
                    if (!finishModLaunchCheck(profile, gameDir)) return;
                    if (needsRepair) {
                        showModpackRepair(repair, profile, gameDir, () -> startMinecraftDownload(version, versionId));
                        return;
                    }
                    showModLaunchCheck(version, versionId, profile, gameDir, network, rendering,
                            pluginVersion, incompatible);
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!finishModLaunchCheck(profile, gameDir)) return;
                    resetLaunchGameUi();
                    Tools.showError(this, error);
                });
            }
        });
    }

    private void showModpackRepair(ModpackRepair repair, MinecraftProfile profile, File gameDir,
                                   Runnable retryLaunch) {
        boolean physics = repair.needsPhysicsDroid();
        AlertDialog.Builder builder = Tools.createStyledDialogBuilder(this)
                .setTitle(physics ? R.string.physics_droid_title : R.string.pack_files_missing)
                .setMessage(physics ? getString(R.string.physics_droid_message)
                        : getString(repair.canDownload() ? R.string.pack_repair_message
                                : R.string.pack_manual_message, repair.fileList()))
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> resetLaunchGameUi());
        if (repair.canDownload()) {
            builder.setPositiveButton(R.string.pack_repair_download, (dialog, which) -> {
                if (!isLaunchProfileCurrent(profile, gameDir)) {
                    resetLaunchGameUi();
                    return;
                }
                mModLaunchCheckPending = true;
                AlertDialog progress = Tools.createStyledDialogBuilder(this)
                        .setTitle(R.string.pack_repair_download)
                        .setMessage(R.string.pack_repair_checking)
                        .setCancelable(false).create();
                Tools.styleDialog(progress);
                progress.show();
                PojavApplication.sExecutorService.execute(() -> {
                    try {
                        repair.install(getString(R.string.curseforge_api_key), (number, name) ->
                                runOnUiThread(() -> {
                                    if (!isDestroyed() && progress.isShowing()) {
                                        progress.setMessage(getString(R.string.pack_repair_progress,
                                                number, repair.count(), name));
                                    }
                                }));
                        runOnUiThread(() -> {
                            if (!isDestroyed()) progress.dismiss();
                            if (finishModLaunchCheck(profile, gameDir)) retryLaunch.run();
                        });
                    } catch (IOException | RuntimeException error) {
                        runOnUiThread(() -> {
                            if (!isDestroyed()) progress.dismiss();
                            if (!finishModLaunchCheck(profile, gameDir)) return;
                            resetLaunchGameUi();
                            Tools.showError(this, error);
                        });
                    }
                });
            });
        }
        AlertDialog dialog = builder.create();
        dialog.setOnCancelListener(ignored -> resetLaunchGameUi());
        Tools.styleDialog(dialog);
        dialog.show();
    }

    private boolean finishModLaunchCheck(MinecraftProfile profile, File gameDir) {
        mModLaunchCheckPending = false;
        if (isFinishing() || isDestroyed()) return false;
        if (isLaunchProfileCurrent(profile, gameDir)) return true;
        resetLaunchGameUi();
        return false;
    }

    private boolean isLaunchProfileCurrent(MinecraftProfile profile, File gameDir) {
        return LauncherProfiles.getCurrentProfile() == profile
                && gameDir.equals(Tools.getGameDirPath(profile));
    }

    private void showModLaunchCheck(@Nullable JMinecraftVersionList.Version version, String versionId,
                                    MinecraftProfile profile, File gameDir,
                                    ModConflictDetector.Conflict networkConflict,
                                    ModConflictDetector.Conflict renderingConflict,
                                    String pluginMinecraftVersion, java.util.List<File> incompatibleMods) {
        if (networkConflict != null) {
            showNetworkModConflictDialog(networkConflict, version, versionId);
            return;
        }
        if (renderingConflict != null) {
            AlertDialog dialog = Tools.createStyledDialogBuilder(this)
                    .setTitle(R.string.render_mod_conflict_title)
                    .setMessage(R.string.render_mod_conflict_message)
                    .setPositiveButton(R.string.android_incompatible_mods_disable, (ignored, which) -> {
                        if (renderingConflict.disableRecommended()) startMinecraftDownload(version, versionId);
                        else {
                            resetLaunchGameUi();
                            Tools.showError(this, new IOException("Unable to disable "
                                    + renderingConflict.recommendedDisable.getName()));
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, (ignored, which) -> resetLaunchGameUi())
                    .create();
            dialog.setOnCancelListener(ignored -> resetLaunchGameUi());
            Tools.styleDialog(dialog);
            dialog.show();
            return;
        }
        if (!incompatibleMods.isEmpty()) {
            showIncompatibleNativeModsDialog(incompatibleMods, pluginMinecraftVersion, profile, gameDir,
                    () -> startMinecraftDownloadUnchecked(version, versionId));
            return;
        }
        startMinecraftDownloadUnchecked(version, versionId);
    }

    private void showNetworkModConflictDialog(@NonNull ModConflictDetector.Conflict conflict,
                                              @Nullable JMinecraftVersionList.Version version,
                                              @NonNull String versionId) {
        AlertDialog dialog = Tools.createStyledDialogBuilder(this)
                .setTitle(R.string.network_mod_conflict_title)
                .setMessage(getString(R.string.network_mod_conflict_message,
                        conflict.first.getName(), conflict.second.getName()))
                .setIcon(R.drawable.minecraft_tnt)
                .setPositiveButton(R.string.android_incompatible_mods_disable, (ignored, which) -> {
                    if (conflict.disableRecommended()) {
                        startMinecraftDownload(version, versionId);
                    } else {
                        resetLaunchGameUi();
                        Tools.showError(this, new IOException(
                                "Unable to disable " + conflict.recommendedDisable.getName()));
                    }
                })
                .setNegativeButton(android.R.string.cancel, (ignored, which) -> resetLaunchGameUi())
                .create();
        Tools.styleDialog(dialog);
        dialog.setOnCancelListener(ignored -> resetLaunchGameUi());
        dialog.show();
    }

    private void startMinecraftDownloadUnchecked(@Nullable JMinecraftVersionList.Version version,
                                                  @NonNull String versionId) {
        startMinecraftDownloadUnchecked(version, versionId, null);
    }

    private void startMinecraftDownloadUnchecked(@Nullable JMinecraftVersionList.Version version,
                                                  @NonNull String versionId, @Nullable String worldsGuest) {
        if (mAccessLaunchPending) return;
        mAccessLaunchPending = true;
        net.kdt.pojavlaunch.utils.BattlyAccessManager.guard(this, () -> {
            mAccessLaunchPending = false;
            mGameExitGeneration++;
            mGameExitInfoShown = false;
            mPendingExitReport = null;
            new MinecraftDownloader().start(this, version, versionId,
                    new ContextAwareDoneListener(this, versionId, worldsGuest));
        }, () -> {
            mAccessLaunchPending = false;
            resetLaunchGameUi();
        });
    }

    private String resolvePluginMinecraftVersion(@Nullable JMinecraftVersionList.Version version,
                                                  @NonNull String versionId) {
        if (version != null && Tools.isValidString(version.inheritsFrom)) {
            return version.inheritsFrom;
        }
        if (version == null && VersionInstallState.hasLocalMetadata(
                new File(Tools.DIR_HOME_VERSION), versionId)) {
            try {
                JMinecraftVersionList.Version local = Tools.getVersionInfo(versionId);
                if (local != null && Tools.isValidString(local.inheritsFrom)) {
                    return local.inheritsFrom;
                }
            } catch (RuntimeException exception) {
                Log.w("LauncherActivity", "Could not resolve base version for native mod check", exception);
            }
        }
        return versionId;
    }

    private void showIncompatibleNativeModsDialog(@NonNull java.util.List<File> mods,
                                                   @NonNull String minecraftVersion,
                                                   MinecraftProfile profile, File gameDir,
                                                   @NonNull Runnable continuation) {
        StringBuilder names = new StringBuilder();
        for (File mod : mods) {
            if (names.length() > 0) names.append('\n');
            names.append("- ").append(mod.getName());
        }
        AlertDialog dialog = Tools.createStyledDialogBuilder(this)
                .setTitle(R.string.android_incompatible_mods_title)
                .setMessage(getString(R.string.android_incompatible_mods_message, names.toString()))
                .setIcon(R.drawable.minecraft_tnt)
                .setPositiveButton(R.string.android_incompatible_mods_disable, (ignored, which) -> {
                    if (!isLaunchProfileCurrent(profile, gameDir)) {
                        resetLaunchGameUi();
                        return;
                    }
                    mModLaunchCheckPending = true;
                    PojavApplication.sExecutorService.execute(() -> {
                        try {
                            Tools.disableAndroidIncompatibleNativeMods(getApplicationContext(),
                                    minecraftVersion, gameDir);
                            runOnUiThread(() -> {
                                if (finishModLaunchCheck(profile, gameDir)) continuation.run();
                            });
                        } catch (RuntimeException error) {
                            runOnUiThread(() -> {
                                if (!finishModLaunchCheck(profile, gameDir)) return;
                                resetLaunchGameUi();
                                Tools.showError(this, error);
                            });
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, (ignored, which) -> resetLaunchGameUi())
                .create();
        Tools.styleDialog(dialog);
        dialog.setOnCancelListener(ignored -> resetLaunchGameUi());
        dialog.show();
    }

    private void resetLaunchGameUi() {
        ExtraCore.setValue(ExtraConstants.LAUNCH_GAME_UI_RESET, true);
    }

    private final TaskCountListener mDoubleLaunchPreventionListener = taskCount -> {
        // Hide the notification that starts the game if there are tasks executing.
        // Prevents the user from trying to launch the game with tasks ongoing.
        if (taskCount > 0) {
            Tools.runOnUiThread(() -> mNotificationManager.cancel(NotificationUtils.NOTIFICATION_ID_GAME_START));
        }
    };

    private ActivityResultLauncher<String> mRequestNotificationPermissionLauncher;
    private ActivityResultLauncher<String> mRequestMicrophonePermissionLauncher;
    private WeakReference<Runnable> mRequestNotificationPermissionRunnable;
    private WeakReference<Runnable> mRequestMicrophonePermissionRunnable;

    @Override
    public boolean setFullscreen() {
        return true;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pojav_launcher);
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(mFragmentCallbackListener, false);
        TextView buildBadge = findViewById(R.id.launcher_build_badge);
        buildBadge.setText(getString(R.string.launcher_mobile_badge_dynamic, BuildConfig.VERSION_NAME));
        if (takeWorldsLink(getIntent())) {
            if (savedInstanceState != null) mPendingWorldsLinkCode = null;
        } else {
            handleBattlyOAuthIntent(getIntent());
        }
        FragmentManager fragmentManager = getSupportFragmentManager();
        // If we don't have a back stack root yet...
        if (fragmentManager.getBackStackEntryCount() < 1) {
            // Manually add the first fragment to the backstack to get easily back to it
            // There must be a better way to handle the root though...
            // (artDev: No, there is not. I've spent days researching this for another
            // unrelated project.)
            fragmentManager.beginTransaction()
                    .setReorderingAllowed(true)
                    .addToBackStack("ROOT")
                    .add(R.id.container_fragment, MainMenuFragment.class, null, "ROOT").commit();
        }

        if (!BattlyOfflineMode.isOffline(this)) {
            PojavApplication.sExecutorService.execute(IconCacheJanitor::runJanitor);
        }
        mRequestNotificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isAllowed -> {
                    if (!isAllowed)
                        handleNoNotificationPermission();
                    Runnable runnable = Tools.getWeakReference(mRequestNotificationPermissionRunnable);
                    if (runnable != null)
                        runnable.run();
                });
        mRequestMicrophonePermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isAllowed -> {
                    if (!isAllowed)
                        handleNoNotificationPermission();
                    else {
                        Runnable runnable = Tools.getWeakReference(mRequestMicrophonePermissionRunnable);
                        if (runnable != null)
                            runnable.run();
                    }
                });
        getWindow().setBackgroundDrawable(null);
        bindViews();
        registerBattlyInAppReceiver();
        registerBattlyWorldsInviteReceiver();

        mWelcomeOpen = savedInstanceState != null && savedInstanceState.getBoolean(STATE_WELCOME_OPEN);
        boolean appLaunch = savedInstanceState == null && Intent.ACTION_MAIN.equals(getIntent().getAction());
        mNoticePending = appLaunch;
        boolean trailer = appLaunch && BattlyUpdateVideoDialog.pending(this);
        if (trailer || mWelcomeOpen || pendingWelcome()) {
            launcherContent().setVisibility(View.INVISIBLE);
        }
        if (mWelcomeOpen) return;
        if (trailer || OnboardingActivity.needsSetup()) CreatorCampaign.load(this, null);
        if (trailer) {
            LauncherIntro.show(this, () -> BattlyUpdateVideoDialog.showIfNeeded(this,
                    this::continueLauncherStartupAfterTrailer));
        } else if (appLaunch && pendingWelcome()) {
            LauncherIntro.show(this, this::continueLauncherStartupAfterTrailer);
        } else {
            continueLauncherStartupAfterTrailer();
            if (appLaunch) LauncherIntro.show(this, null);
        }
    }

    private View launcherContent() {
        return ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
    }

    private boolean pendingWelcome() {
        return OnboardingActivity.needsSetup() || OnboardingActivity.needsNews();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putBoolean(STATE_WELCOME_OPEN, mWelcomeOpen);
        super.onSaveInstanceState(outState);
    }

    private void continueLauncherStartupAfterTrailer() {
        if (mLauncherStartupInitialized || isFinishing()
                || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
            return;
        }
        if (getSupportFragmentManager().isStateSaved()) {
            mStartupDeferred = true;
            return;
        }
        if (mWelcomeOpen) return;
        if (pendingWelcome()) {
            mWelcomeOpen = true;
            mWelcomeLauncher.launch(new Intent(this, OnboardingActivity.class)
                    .putExtra(OnboardingActivity.EXTRA_WHATS_NEW, !OnboardingActivity.needsSetup()));
            return;
        }
        launcherContent().setVisibility(View.VISIBLE);
        mLauncherStartupInitialized = true;

        if (!BattlyOfflineMode.isOffline(this)) {
            PojavApplication.sExecutorService.execute(
                    () -> PromotedServersManager.syncAllAtLauncherStart(getApplicationContext()));
        }

        mNotificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        ProgressKeeper.addTaskCountListener(mDoubleLaunchPreventionListener);
        ProgressKeeper.addTaskCountListener((mProgressServiceKeeper = new ProgressServiceKeeper(this)));

        mSettingsButton.setOnClickListener(v -> {
            LauncherMotion.accent(v);
            openTab(SettingsHubFragment.class, SETTING_FRAGMENT_TAG);
        });
        findViewById(R.id.bui_home).setOnClickListener(v -> openTab(MainMenuFragment.class, "ROOT"));
        findViewById(R.id.bui_instances).setOnClickListener(v -> openTab(InstanceManagerFragment.class, InstanceManagerFragment.TAG));
        findViewById(R.id.library_button).setOnClickListener(v -> openTab(LibraryCenterFragment.class, LibraryCenterFragment.TAG));
        findViewById(R.id.social_button).setOnClickListener(v -> openTab(BattlySocialFragment.class, BattlySocialFragment.TAG));
        findViewById(R.id.news_button).setOnClickListener(v -> openTab(ControlHubFragment.class, ControlHubFragment.TAG));
        findViewById(R.id.news_button).setOnLongClickListener(v -> {
            Tools.swapFragment(this, GamepadMapperFragment.class, GamepadMapperFragment.TAG, null);
            return true;
        });
        findViewById(R.id.bui_notifications).setOnClickListener(v -> {
            LauncherMotion.accent(v);
            openTab(LauncherNewsFragment.class, LauncherNewsFragment.TAG);
        });
        mBackButton.setOnClickListener(v -> onBackPressed());
        mHomeButton.setOnClickListener(v -> Tools.backToMainMenu(this));
        ProgressKeeper.addTaskCountListener(mProgressLayout);
        ExtraCore.addExtraListener(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener);
        ExtraCore.addExtraListener(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod);

        // Force login screen if no accounts are configured.
        // executePendingTransactions() ensures MainMenuFragment is committed
        // before the listener fires, so findFragmentById() returns a valid fragment.
        if (getSupportFragmentManager().isStateSaved()) {
            Log.w("LauncherActivity", "Startup skipped because FragmentManager state is already saved");
            return;
        }
        getSupportFragmentManager().executePendingTransactions();
        if (PojavProfile.getAllProfilesList().isEmpty()) {
            ExtraCore.setValue(ExtraConstants.SELECT_AUTH_METHOD, true);
        }

        ExtraCore.addExtraListener(ExtraConstants.LAUNCH_GAME, mLaunchGameListener);

        new AsyncVersionList().getVersionList(versions -> ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, versions),
                false);

        mInstallTracker = new ModloaderInstallTracker(this);

        mProgressLayout.observe(ProgressLayout.DOWNLOAD_MINECRAFT);
        mProgressLayout.observe(ProgressLayout.UNPACK_RUNTIME);
        mProgressLayout.observe(ProgressLayout.INSTALL_MODPACK);
        mProgressLayout.observe(ProgressLayout.AUTHENTICATE_MICROSOFT);
        mProgressLayout.observe(ProgressLayout.DOWNLOAD_VERSION_LIST);
        BattlyWorldsInvites.handleLauncherIntent(this, getIntent());
        handleBattlySocialIntent(getIntent());
        handleSharedInstallationIntent(getIntent());
        showGameExitInfoIfNeeded(getIntent());
        showPendingWorldsLink();
        if (mLauncherResumed) resumeLauncherServices();
    }

    private void requestStartupPermissions() {
        mStartupPromptHandler.postDelayed(() -> {
            if (canShowStartupPrompt()) checkNotificationPermission(this::ensureJavaRuntimeAfterStartup);
        }, 900);
    }

    private boolean canShowStartupPrompt() {
        return !mActivityDestroyed
                && !isFinishing()
                && !isDestroyed()
                && getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED);
    }

    private void ensureJavaRuntimeAfterStartup() {
        JavaRuntimeInstallDialog.ensureJava8(this, () -> runOnUiThread(() -> {
            mStartupPromptsFinished = true;
            requestStartupNotice();
        }));
    }

    private boolean canShowNotice() {
        return canShowStartupPrompt()
                && !BattlyOfflineMode.isOffline(this) && !mAccessLaunchPending && !mModLaunchCheckPending
                && !mProgressLayout.hasProcesses() && mPendingExitReport == null
                && (mStartupNotice == null || !mStartupNotice.isShowing())
                && getSupportFragmentManager().findFragmentById(R.id.container_fragment) instanceof MainMenuFragment;
    }

    private void requestStartupNotice() {
        if (!mNoticePending || !mStartupPromptsFinished || !canShowStartupPrompt()) return;
        mNoticePending = false;
        int request = ++mNoticeRequest;
        String account = PojavProfile.getCurrentProfileName(this);
        if (account.isEmpty() || BattlyOfflineMode.isOffline(this)) return;
        StartupNotices.load(this, notices -> showNoticeWhenReady(request, account, notices, 10));
    }

    private void showNoticeWhenReady(int request, String account, StartupNotices notices, int attempts) {
        if (request != mNoticeRequest || !canShowNotice()
                || !account.equals(PojavProfile.getCurrentProfileName(this))) return;
        // Android can report the permission result before the activity regains window focus.
        if (!mLauncherResumed || !hasWindowFocus()) {
            if (attempts > 0) mStartupPromptHandler.postDelayed(
                    () -> showNoticeWhenReady(request, account, notices, attempts - 1), 150);
            return;
        }
        mStartupNotice = notices.showNext(this, account);
        if (mStartupNotice != null) mStartupNotice.setOnDismissListener(dialog -> {
            if (mStartupNotice == dialog) mStartupNotice = null;
        });
    }

    public void runStartupPromptsAfterLogin() {
        mStartupPromptChainStarted = false;
        mStartupPromptHandler.postDelayed(
                () -> runStartupPromptChain(false),
                650
        );
    }

    public void maybeRunStartupPrompts() {
        if (mLauncherStartupInitialized) runStartupPromptChain(true);
    }

    private void runStartupPromptChain(boolean requireAccount) {
        if (mStartupPromptChainStarted || (requireAccount && PojavProfile.getAllProfilesList().isEmpty())) {
            return;
        }
        mStartupPromptChainStarted = true;
        BattlyPlusManager.refreshAsync(this, plus ->
                BattlyPlusWelcomeDialog.showIfNeeded(this, this::requestStartupPermissions));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        ++mNoticeRequest;
        mNoticePending = Intent.ACTION_MAIN.equals(intent.getAction());
        if (takeWorldsLink(intent)) {
            if (mLauncherStartupInitialized) showPendingWorldsLink();
            return;
        }
        setIntent(intent);
        if (mNoticePending) LauncherIntro.show(this, this::requestStartupNotice);
        handleBattlyOAuthIntent(intent);
        BattlyWorldsInvites.handleLauncherIntent(this, intent);
        handleBattlySocialIntent(intent);
        handleSharedInstallationIntent(intent);
        showGameExitInfoIfNeeded(intent);
    }

    private boolean takeWorldsLink(Intent intent) {
        if (!Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData() == null
                || !"/mobile/worlds/join".equals(intent.getData().getPath())) return false;
        // A web link never supplies trusted notification extras or launch parameters.
        setIntent(new Intent());
        mPendingWorldsLinkCode = BattlyWorldsInviteLink.parse(intent.getDataString());
        if (mPendingWorldsLinkCode == null) {
            Toast.makeText(this, R.string.battlyworlds_invalid_code, Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private void showPendingWorldsLink() {
        String code = mPendingWorldsLinkCode;
        mPendingWorldsLinkCode = null;
        if (code != null) confirmWorldsLink(code);
    }

    public void confirmWorldsLink(String code) {
        if (isFinishing() || isDestroyed()) return;
        if (mWorldsLinkDialog != null && mWorldsLinkDialog.isShowing()) return;
        mWorldsLinkDialog = BattlyWorldsInvites.confirmLink(this, code, () -> {
            if (mProgressLayout.hasProcesses() || mAccessLaunchPending || mModLaunchCheckPending
                    || BattlyWorldsInvites.hasPendingLaunchVersion() || BattlyWorldsInvites.isGameActive(this)) {
                Toast.makeText(this, R.string.bw_link_busy, Toast.LENGTH_LONG).show();
                return;
            }
            if (mAccountSpinner.getSelectedAccount() == null) {
                Toast.makeText(this, R.string.no_saved_accounts, Toast.LENGTH_LONG).show();
                return;
            }
            BattlyWorldsInvites.acceptLauncherInvite(this, code, "", "", "");
        });
    }

    private void handleBattlyOAuthIntent(Intent intent) {
        if (intent == null || intent.getData() == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return;
        }
        Uri uri = intent.getData();
        if (!"battlymobile".equalsIgnoreCase(uri.getScheme()) || !"oauth".equalsIgnoreCase(uri.getHost())) {
            return;
        }
        String provider = uri.getQueryParameter("provider");
        String token = uri.getQueryParameter("token");
        String nonce = uri.getQueryParameter("nonce");
        if (!Tools.isValidString(provider) || !Tools.isValidString(token)) {
            return;
        }
        if (!net.kdt.pojavlaunch.utils.BattlyOAuthSession.accept(this, provider, token, nonce)) {
            intent.setData(null);
            return;
        }
        intent.setData(null);
        Toast.makeText(this, R.string.battly_login_completing, Toast.LENGTH_SHORT).show();
    }

    private void handleBattlySocialIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(BattlySocialNotifications.EXTRA_OPEN_SOCIAL, false)) {
            return;
        }
        intent.removeExtra(BattlySocialNotifications.EXTRA_OPEN_SOCIAL);
        Tools.MAIN_HANDLER.post(() -> {
            if (isFinishing() || getSupportFragmentManager().isStateSaved()) return;
            Tools.swapFragment(this, BattlySocialFragment.class, BattlySocialFragment.TAG, null);
        });
    }

    private void handleSharedInstallationIntent(Intent intent) {
        if (intent == null || intent.getData() == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return;
        }
        Uri uri = intent.getData();
        String code = null;
        if ("battly".equalsIgnoreCase(uri.getScheme()) && "install".equalsIgnoreCase(uri.getHost())) {
            code = uri.getLastPathSegment();
        } else if ("https".equalsIgnoreCase(uri.getScheme())
                && "battlylauncher.com".equalsIgnoreCase(uri.getHost())
                && uri.getPath() != null
                && uri.getPath().startsWith("/mobile/install/")) {
            code = uri.getLastPathSegment();
        }
        if (code == null || code.trim().isEmpty()) {
            return;
        }
        intent.setData(null);
        String finalCode = code;
        BattlyPlusCloud.importSharedInstallation(this, finalCode, (ok, message) ->
                Toast.makeText(this, message, ok ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show());
    }

    public static boolean openAfterGameExit(Context context, int exitCode, String details) {
        Intent intent = new Intent(context, LauncherActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_GAME_SESSION_CONSUMED, true);
        boolean unexpected = consumeGameSessionWasUnexpected(context, exitCode, details);
        if (unexpected) {
            intent.putExtra(EXTRA_GAME_EXIT_CODE, exitCode);
            if (details != null && !details.trim().isEmpty()) {
                intent.putExtra(EXTRA_GAME_EXIT_DETAILS, details.trim());
            }
        }
        context.startActivity(intent);
        return unexpected;
    }

    public static void openAfterExpectedGameExit(Context context) {
        openAfterExpectedGameExit(context, new Intent(context, LauncherActivity.class));
    }

    public static void openAfterExpectedGameExit(Context context, Intent intent) {
        clearGameSession(context);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(EXTRA_GAME_SESSION_CONSUMED, true);
        context.startActivity(intent);
    }

    public static void markGameSessionStarting(Context context, String versionId) {
        File latestLog = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
        context.getSharedPreferences(GAME_SESSION_PREFS, MODE_PRIVATE).edit()
                .putBoolean(GAME_SESSION_ACTIVE, true)
                .putString(GAME_SESSION_VERSION, versionId == null ? "" : versionId)
                .putLong(GAME_SESSION_LOG_OFFSET, latestLog.isFile() ? latestLog.length() : 0L)
                .apply();
    }

    private static boolean consumeGameSessionWasUnexpected(Context context, int exitCode, String details) {
        android.content.SharedPreferences session = context.getSharedPreferences(GAME_SESSION_PREFS, MODE_PRIVATE);
        boolean active = session.getBoolean(GAME_SESSION_ACTIVE, false);
        long logOffset = session.getLong(GAME_SESSION_LOG_OFFSET, 0L);
        clearGameSession(context);

        if (!active) return GameSessionExitClassifier.endedUnexpectedly(exitCode, details, null);

        File latestLog = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
        if (!latestLog.isFile()) {
            return GameSessionExitClassifier.endedUnexpectedly(exitCode, details, null);
        }
        try {
            String log = readGameSessionLog(latestLog, logOffset);
            return GameSessionExitClassifier.endedUnexpectedly(exitCode, details, log);
        } catch (IOException exception) {
            Log.w("LauncherActivity", "Unable to classify the completed game session", exception);
            return GameSessionExitClassifier.endedUnexpectedly(exitCode, details, null);
        }
    }

    private static void clearGameSession(Context context) {
        context.getSharedPreferences(GAME_SESSION_PREFS, MODE_PRIVATE).edit().clear().commit();
    }

    private void inspectReturnedGameSession() {
        android.content.SharedPreferences session = getSharedPreferences(GAME_SESSION_PREFS, MODE_PRIVATE);
        if (!session.getBoolean(GAME_SESSION_ACTIVE, false)) return;
        String version = session.getString(GAME_SESSION_VERSION, "");
        long logOffset = session.getLong(GAME_SESSION_LOG_OFFSET, 0L);
        session.edit().clear().apply();

        int generation = mGameExitGeneration;
        PojavApplication.sExecutorService.execute(() -> {
            File latestLog = new File(Tools.DIR_GAME_HOME, "latestlog.txt");
            if (!latestLog.isFile()) return;
            try {
                String log = readGameSessionLog(latestLog, logOffset);
                if (!GameSessionExitClassifier.endedUnexpectedly(log)) return;
                runOnUiThread(() -> {
                    if (generation != mGameExitGeneration || isFinishing() || isDestroyed()) return;
                    mGameExitInfoShown = false;
                    showGameExitInfoIfNeeded(new Intent()
                            .putExtra(EXTRA_GAME_EXIT_CODE, -1)
                            .putExtra(EXTRA_GAME_EXIT_DETAILS, "Minecraft " + version));
                });
            } catch (IOException exception) {
                Log.w("LauncherActivity", "Unable to inspect the previous game session", exception);
            }
        });
    }

    private static String readGameSessionLog(File file, long requestedOffset) throws IOException {
        long length = file.length();
        long offset = requestedOffset >= 0 && requestedOffset <= length ? requestedOffset : 0L;
        long available = length - offset;
        if (available > 256 * 1024L) offset = length - 256 * 1024L;
        byte[] bytes = new byte[(int) (length - offset)];
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            input.seek(offset);
            input.readFully(bytes);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void showGameExitInfoIfNeeded(Intent intent) {
        if (intent != null && intent.getBooleanExtra(EXTRA_GAME_SESSION_CONSUMED, false)) {
            // SharedPreferences are cached per process. Clear the launcher's cached copy even
            // though the :game process already consumed the same session on disk.
            clearGameSession(this);
            intent.removeExtra(EXTRA_GAME_SESSION_CONSUMED);
        }
        if (mGameExitInfoShown || intent == null || !intent.hasExtra(EXTRA_GAME_EXIT_CODE)) {
            return;
        }
        int exitCode = intent.getIntExtra(EXTRA_GAME_EXIT_CODE, 0);
        String details = intent.getStringExtra(EXTRA_GAME_EXIT_DETAILS);
        intent.removeExtra(EXTRA_GAME_EXIT_CODE);
        intent.removeExtra(EXTRA_GAME_EXIT_DETAILS);
        if (exitCode == 0 && (details == null || details.trim().isEmpty())) {
            return;
        }
        mGameExitInfoShown = true;
        int generation = ++mGameExitGeneration;
        MinecraftProfile crashProfile = LauncherProfiles.getCurrentProfile();
        PojavApplication.sExecutorService.execute(() -> {
            CrashAnalysisEngine.Report result = null;
            try {
                result = CrashAnalysisEngine.analyze(crashProfile, exitCode, details);
            } catch (RuntimeException error) {
                Log.w("LauncherActivity", "Cannot analyze the game log", error);
            }
            CrashAnalysisEngine.Report report = result;
            runOnUiThread(() -> {
                if (generation != mGameExitGeneration || isFinishing() || isDestroyed()) return;
                mPendingExitReport = () -> showExitReport(crashProfile, exitCode, details, report);
                showPendingExitReport();
            });
        });
    }

    @Override protected void onResumeFragments() {
        super.onResumeFragments();
        showPendingExitReport();
    }

    private void showPendingExitReport() {
        if (mPendingExitReport == null || !mLauncherResumed || isFinishing() || isDestroyed()
                || getSupportFragmentManager().isStateSaved()) return;
        Runnable pending = mPendingExitReport;
        mPendingExitReport = null;
        pending.run();
    }

    private void showExitReport(MinecraftProfile crashProfile, int exitCode, String details,
                                @Nullable CrashAnalysisEngine.Report report) {
        String message = getString(R.string.minecraft_crash_message, exitCode);
        if (details != null && !details.trim().isEmpty()) {
            message += "\n\n" + details.trim();
        }
        if (report != null && CrashReportDialog.showModRecovery(this, crashProfile, report)) return;
        if (report != null && report.modCompatibility.detected) {
            Tools.swapFragment(this, ModCompatibilityFragment.class,
                    ModCompatibilityFragment.TAG,
                    ModCompatibilityFragment.createArguments(report.modCompatibility));
            return;
        }
        CrashAnalysisEngine.Finding primaryFinding = report == null || report.findings.isEmpty() ? null : report.findings.get(0);
        if (primaryFinding != null) {
            switch (primaryFinding.code) {
                case "lwjgl_agent": message += "\n\n" + getString(R.string.crash_lwjgl_agent); break;
                case "spirv_tooling": message += "\n\n" + getString(R.string.crash_spirv); break;
                case "native_architecture": message += "\n\n" + getString(R.string.crash_native_arch); break;
                case "java_heap": message += "\n\n" + getString(R.string.crash_heap_full); break;
                case "native_memory": message += "\n\n" + getString(R.string.crash_native_memory); break;
                case "memory": message += "\n\n" + getString(R.string.crash_heap_reserve); break;
                case "memory_other": message += "\n\n" + getString(R.string.crash_memory_other); break;
                default: message += "\n\n" + primaryFinding.title + "\n" + primaryFinding.recommendation;
            }
        }
        androidx.appcompat.app.AlertDialog.Builder builder = Tools.createStyledDialogBuilder(this)
                .setTitle(R.string.minecraft_crash_title)
                .setMessage(message)
                .setPositiveButton(R.string.minecraft_crash_view_logs,
                        (dialog, which) -> Tools.swapFragment(this, LogViewerFragment.class, LogViewerFragment.TAG, null))
                .setNegativeButton(android.R.string.ok, null);
        if (crashProfile != null && CrashAnalysisEngine.canApplyRecovery(primaryFinding)) {
            builder.setNeutralButton(R.string.crash_apply_recovery, (dialog, which) -> {
                if (crashProfile != LauncherProfiles.getCurrentProfile()) {
                    Toast.makeText(this, R.string.crash_mod_changed, Toast.LENGTH_LONG).show();
                    return;
                }
                PojavApplication.sExecutorService.execute(() -> {
                    try {
                        boolean changed = CrashAnalysisEngine.applyRecovery(crashProfile, primaryFinding);
                        if (changed) LauncherProfiles.write();
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(this, changed ? R.string.crash_recovery_applied
                                    : R.string.crash_recovery_manual, Toast.LENGTH_LONG).show();
                        });
                    } catch (Exception exception) {
                        runOnUiThread(() -> {
                            if (!isFinishing() && !isDestroyed()) Tools.showError(this, exception);
                        });
                    }
                });
            });
        }
        Tools.showStyledDialog(builder);
    }

    private boolean mLauncherResumed, mStartupDeferred;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener serviceAccountChange =
            (preferences, key) -> {
                if (!mLauncherResumed || !mLauncherStartupInitialized || BattlyOfflineMode.isOffline(this)) return;
                BattlyWorldsInvites.startInvitePolling(this);
                BattlySocialManager.heartbeatLauncher(this);
            };

    @Override
    protected void onResume() {
        super.onResume();
        mLauncherResumed = true;
        if (mStartupDeferred) {
            mStartupDeferred = false;
            continueLauncherStartupAfterTrailer();
        } else if (mLauncherStartupInitialized && !isFinishing()) resumeLauncherServices();
    }

    private void resumeLauncherServices() {
        PojavProfile.getPrefs(this).registerOnSharedPreferenceChangeListener(serviceAccountChange);
        LauncherMotion.resume(getWindow().getDecorView());
        net.kdt.pojavlaunch.presencex.PresenceX.launcher(this, true);
        net.kdt.pojavlaunch.utils.BattlyAccessManager.checkOnResume(this);
        ContextExecutor.setActivity(this);
        inspectReturnedGameSession();
        applyLauncherBackground();
        if (!BattlyOfflineMode.isOffline(this)) {
            BattlyWorldsInvites.heartbeat(this);
            BattlyWorldsInvites.startInvitePolling(this);
            BattlySocialManager.heartbeatLauncher(this);
        } else {
            BattlyWorldsInvites.stopInvitePolling();
        }
        if (mInstallTracker != null) {
            mInstallTracker.attach();
        }
        BattlyInAppMessaging.showPendingIfAny(this);
        maybeRunStartupPrompts();
    }

    @Override
    protected void onPause() {
        if (mStartupNotice != null) mStartupNotice.pausePlayback();
        mLauncherResumed = false;
        // The launcher stays alive while Minecraft owns the display.
        if (mBackgroundAnimationRunnable != null) stopAnimatedBackground();
        if (mLauncherBackgroundVideo != null && mLauncherBackgroundVideo.getVisibility() == View.VISIBLE) {
            stopVideoBackground();
        }
        PojavProfile.getPrefs(this).unregisterOnSharedPreferenceChangeListener(serviceAccountChange);
        net.kdt.pojavlaunch.presencex.PresenceX.launcher(this, false);
        net.kdt.pojavlaunch.utils.BattlyAccessManager.stopWatching(this);
        BattlyWorldsInvites.stopInvitePolling();
        BattlyUsageStatsManager.stopLauncherSession(this);
        super.onPause();
        ContextExecutor.clearActivity();
        if (mInstallTracker != null) {
            mInstallTracker.detach();
        }
    }

    @Override
    protected void onDestroy() {
        if (mStartupNotice != null) mStartupNotice.dismiss();
        if (mWorldsLinkDialog != null) mWorldsLinkDialog.dismiss();
        mActivityDestroyed = true;
        net.kdt.pojavlaunch.utils.BattlyAccessManager.release(this);
        mStartupPromptHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
        mProgressLayout.cleanUpObservers();
        ProgressKeeper.removeTaskCountListener(mProgressLayout);
        if (mProgressServiceKeeper != null) {
            ProgressKeeper.removeTaskCountListener(mProgressServiceKeeper);
        }
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.BACK_PREFERENCE, mBackPreferenceListener);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.SELECT_AUTH_METHOD, mSelectAuthMethod);
        ExtraCore.removeExtraListenerFromValue(ExtraConstants.LAUNCH_GAME, mLaunchGameListener);

        getSupportFragmentManager().unregisterFragmentLifecycleCallbacks(mFragmentCallbackListener);
        if (mBattlyInAppReceiver != null) {
            try {
                unregisterReceiver(mBattlyInAppReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mBattlyInAppReceiver = null;
        }
        if (mBattlyWorldsInviteReceiver != null) {
            try {
                unregisterReceiver(mBattlyWorldsInviteReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mBattlyWorldsInviteReceiver = null;
        }
        stopAnimatedBackground();
        stopVideoBackground();
    }

    private void registerBattlyWorldsInviteReceiver() {
        if (mBattlyWorldsInviteReceiver != null) return;
        mBattlyWorldsInviteReceiver = BattlyWorldsInvites.createLauncherInviteReceiver(this);
        ContextCompat.registerReceiver(this, mBattlyWorldsInviteReceiver,
                BattlyWorldsInvites.inviteIntentFilter(), ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    private void registerBattlyInAppReceiver() {
        if (mBattlyInAppReceiver != null) {
            return;
        }
        mBattlyInAppReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                BattlyInAppMessaging.showFromIntent(LauncherActivity.this, intent);
            }
        };
        IntentFilter filter = new IntentFilter(BattlyInAppMessaging.ACTION_SHOW_IN_APP_MESSAGE);
        ContextCompat.registerReceiver(this, mBattlyInAppReceiver, filter,
                ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    /** Custom implementation to feel more natural when a backstack isn't present */
    @Override
    public void onBackPressed() {
        Fragment currentFragment = getSupportFragmentManager().findFragmentById(R.id.container_fragment);
        if (currentFragment instanceof SelectAuthFragment && PojavProfile.getAllProfilesList().isEmpty()) {
            return;
        }

        MicrosoftLoginFragment fragment = (MicrosoftLoginFragment) getVisibleFragment(MicrosoftLoginFragment.TAG);
        if (fragment != null) {
            if (fragment.canGoBack()) {
                fragment.goBack();
                return;
            }
        }

        // Check if we are at the root then
        if (getVisibleFragment("ROOT") != null) {
            finish();
        }

        super.onBackPressed();
    }

    @Override
    public void onAttachedToWindow() {
        LauncherPreferences.computeNotchSize(this);
    }

    @SuppressWarnings("SameParameterValue")
    private Fragment getVisibleFragment(String tag) {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag(tag);
        if (fragment != null && fragment.isVisible()) {
            return fragment;
        }
        return null;
    }

    @SuppressWarnings("unused")
    private Fragment getVisibleFragment(int id) {
        Fragment fragment = getSupportFragmentManager().findFragmentById(id);
        if (fragment != null && fragment.isVisible()) {
            return fragment;
        }
        return null;
    }

    private void checkNotificationPermission() {
        checkNotificationPermission(null);
    }

    private void checkNotificationPermission(Runnable afterDone) {
        if (LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK ||
                checkForNotificationPermission()) {
            if (afterDone != null) {
                afterDone.run();
            }
            return;
        }

        if (ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.POST_NOTIFICATIONS)) {
            showNotificationPermissionReasoning(afterDone);
            return;
        }
        askForNotificationPermission(afterDone);
    }

    private void showNotificationPermissionReasoning(Runnable afterDone) {
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(this)
                .setTitle(R.string.notification_permission_dialog_title)
                .setMessage(R.string.notification_permission_dialog_text)
                .setPositiveButton(android.R.string.ok, (d, w) -> askForNotificationPermission(afterDone))
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    handleNoNotificationPermission();
                    if (afterDone != null) {
                        afterDone.run();
                    }
                }));
    }

    private void handleNoNotificationPermission() {
        LauncherPreferences.PREF_SKIP_NOTIFICATION_PERMISSION_CHECK = true;
        LauncherPreferences.DEFAULT_PREF.edit()
                .putBoolean(LauncherPreferences.PREF_KEY_SKIP_NOTIFICATION_CHECK, true)
                .apply();
        Toast.makeText(this, R.string.notification_permission_toast, Toast.LENGTH_LONG).show();
    }

    public boolean checkForNotificationPermission() {
        return Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_DENIED;
    }

    public boolean checkForMicrophonePermission() {
        return ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_DENIED;
    }

    public void askForNotificationPermission(Runnable onSuccessRunnable) {
        if (Build.VERSION.SDK_INT < 33)
            return;
        if (onSuccessRunnable != null) {
            mRequestNotificationPermissionRunnable = new WeakReference<>(onSuccessRunnable);
        }
        mRequestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }

    public void askForMicrophonePermission(Runnable onSuccessRunnable) {
        if (onSuccessRunnable != null) {
            mRequestMicrophonePermissionRunnable = new WeakReference<>(onSuccessRunnable);
        }
        mRequestMicrophonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
    }

    public void completeMojangLogin(@NonNull String username, @NonNull String token,
                                    @Nullable String profileId) {
        Log.i("LauncherActivity", "Completing account login for " + username);
        if (mAccountSpinner == null) {
            ExtraCore.setValue(ExtraConstants.MOJANG_LOGIN_TODO,
                    new String[]{username, token, profileId == null ? "" : profileId});
            return;
        }
        mAccountSpinner.completeMojangLogin(
                new String[]{username, token, profileId == null ? "" : profileId});
    }

    public void completeMicrosoftLogin(@NonNull Uri callbackUri) {
        if (mAccountSpinner == null) {
            ExtraCore.setValue(ExtraConstants.MICROSOFT_LOGIN_TODO, callbackUri);
            return;
        }
        mAccountSpinner.completeMicrosoftLogin(callbackUri);
    }

    /** Stuff all the view boilerplate here */
    private void bindViews() {
        mFragmentView = findViewById(R.id.container_fragment);
        mLauncherBackground = findViewById(R.id.launcher_background);
        mLauncherBackgroundNext = findViewById(R.id.launcher_background_next);
        mLauncherBackgroundVideo = findViewById(R.id.launcher_background_video);
        applyLauncherBackground();
        mSettingsButton = findViewById(R.id.setting_button);
        mAccountSpinner = findViewById(R.id.account_spinner);
        mProgressLayout = findViewById(R.id.progress_layout);
        mLauncherHeader = findViewById(R.id.launcher_header);
        LauncherUi.initNavigation(mLauncherHeader);
        mLauncherOverlay = findViewById(R.id.launcher_overlay);
        mLauncherScrim = findViewById(R.id.launcher_scrim);
        mBrandBlock = findViewById(R.id.brand_block);
        mTopActions = findViewById(R.id.top_actions);
        mPanelNavigation = findViewById(R.id.launcher_panel_navigation);
        mBackButton = findViewById(R.id.launcher_back_button);
        mHomeButton = findViewById(R.id.launcher_home_button);
        mPanelTitle = findViewById(R.id.launcher_panel_title);
    }

    private void updateLauncherChrome(@NonNull Fragment fragment) {
        boolean isMainMenu = hasNavigation(fragment);
        if (isMainMenu) {
            int tab = fragment instanceof MainMenuFragment ? R.id.bui_home
                    : fragment instanceof LibraryCenterFragment ? R.id.library_button
                    : fragment instanceof InstanceManagerFragment ? R.id.bui_instances
                    : fragment instanceof ControlHubFragment ? R.id.news_button
                    : fragment instanceof BattlySocialFragment ? R.id.social_button : View.NO_ID;
            LauncherUi.navigation(mLauncherHeader, tab);
        }
        boolean isWelcomePanel = fragment instanceof BattlyPlusWelcomeFragment;
        boolean isControlMarketplace = fragment instanceof ControlMarketplaceFragment;
        boolean isAuthSelect = fragment instanceof SelectAuthFragment;
        boolean fullScreen = isWelcomePanel || isControlMarketplace || isAuthSelect;
        mLauncherScrim.setVisibility(fragment instanceof MainMenuFragment ? View.GONE : View.VISIBLE);
        mLauncherScrim.setBackgroundColor(fullScreen ? 0x6b1f2a36 : 0xef0d151a);
        mSettingsButton.setColorFilter(fragment instanceof SettingsHubFragment ? 0xff92efd2 : 0xffffffff);
        ((ImageButton) findViewById(R.id.bui_notifications)).setColorFilter(
                fragment instanceof LauncherNewsFragment ? 0xff92efd2 : 0xffffffff);

        mSettingsButton.setImageDrawable(ContextCompat.getDrawable(
                getBaseContext(),
                isMainMenu ? R.drawable.bui_settings : R.drawable.ic_menu_home));
        mLauncherHeader.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        mBrandBlock.setVisibility(isMainMenu ? View.VISIBLE : View.GONE);
        mTopActions.setVisibility(isMainMenu ? View.VISIBLE : View.GONE);
        mPanelNavigation.setVisibility((isMainMenu || fullScreen) ? View.GONE : View.VISIBLE);
        if (!isMainMenu && !fullScreen) {
            mPanelTitle.setText(getPanelTitle(fragment));
        }
        mLauncherOverlay.setPadding(0, 0, 0, 0);
    }

    public void applyLauncherBackground() {
        stopAnimatedBackground();
        stopVideoBackground();
        BattlyBackgrounds.applySelectedBackground(this, mLauncherBackground);
        if (mLauncherBackgroundNext != null) {
            mLauncherBackgroundNext.setVisibility(View.GONE);
            mLauncherBackgroundNext.setAlpha(0f);
        }
        if (!mLauncherResumed) return;
        if (BattlyBackgrounds.isCustomVideoSelected(this)) {
            startVideoBackground();
            return;
        }
        if (BattlyBackgrounds.isAnimatedSelected(this)) {
            startAnimatedBackground();
        }
    }

    private void startVideoBackground() {
        if (mLauncherBackgroundVideo == null) {
            return;
        }
        mLauncherBackgroundVideo.setVisibility(View.VISIBLE);
        mLauncherBackgroundVideo.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surfaceTexture,
                                                  int width,
                                                  int height) {
                prepareVideoBackground(surfaceTexture);
            }

            @Override
            public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surfaceTexture,
                                                    int width,
                                                    int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surfaceTexture) {
                releaseVideoBackgroundPlayer();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surfaceTexture) {
            }
        });
        if (mLauncherBackgroundVideo.isAvailable()) {
            prepareVideoBackground(mLauncherBackgroundVideo.getSurfaceTexture());
        }
    }

    private void prepareVideoBackground(@Nullable SurfaceTexture surfaceTexture) {
        if (surfaceTexture == null || isFinishing() || !mLauncherResumed) {
            return;
        }
        releaseVideoBackgroundPlayer();
        Surface surface = new Surface(surfaceTexture);
        MediaPlayer player = new MediaPlayer();
        mLauncherBackgroundPlayer = player;
        try {
            player.setSurface(surface);
            player.setDataSource(this, BattlyBackgrounds.getCustomBackgroundUri(this));
            player.setLooping(true);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(prepared -> {
                if (mLauncherResumed && prepared == mLauncherBackgroundPlayer) prepared.start();
            });
            player.setOnErrorListener((failed, what, extra) -> {
                if (failed != mLauncherBackgroundPlayer) return true;
                stopVideoBackground();
                BattlyBackgrounds.applySelectedBackground(this, mLauncherBackground);
                return true;
            });
            player.prepareAsync();
        } catch (Exception exception) {
            releaseVideoBackgroundPlayer();
            mLauncherBackgroundVideo.setVisibility(View.GONE);
            BattlyBackgrounds.applySelectedBackground(this, mLauncherBackground);
            Log.e("BattlyBackground", "Unable to play selected video background", exception);
        } finally {
            surface.release();
        }
    }

    private void stopVideoBackground() {
        if (mLauncherBackgroundVideo == null) {
            return;
        }
        releaseVideoBackgroundPlayer();
        mLauncherBackgroundVideo.setSurfaceTextureListener(null);
        mLauncherBackgroundVideo.setVisibility(View.GONE);
    }

    private void releaseVideoBackgroundPlayer() {
        MediaPlayer player = mLauncherBackgroundPlayer;
        mLauncherBackgroundPlayer = null;
        if (player == null) {
            return;
        }
        player.setOnPreparedListener(null);
        player.setOnErrorListener(null);
        player.release();
    }

    private void startAnimatedBackground() {
        if (mLauncherBackground == null || mLauncherBackgroundNext == null) {
            return;
        }
        int[] resources = BattlyBackgrounds.getAnimatedBackgroundResources();
        if (resources.length < 2) {
            return;
        }
        mAnimatedBackgroundIndex = 0;
        mLauncherBackground.setImageResource(resources[mAnimatedBackgroundIndex]);
        mLauncherBackground.setScaleX(1.04f);
        mLauncherBackground.setScaleY(1.04f);
        mLauncherBackground.animate()
                .scaleX(1.1f)
                .scaleY(1.1f)
                .setDuration(7600)
                .start();
        mBackgroundAnimationRunnable = () -> {
            int[] currentResources = BattlyBackgrounds.getAnimatedBackgroundResources();
            if (!BattlyBackgrounds.isAnimatedSelected(this) || currentResources.length < 2) {
                stopAnimatedBackground();
                BattlyBackgrounds.applySelectedBackground(this, mLauncherBackground);
                return;
            }
            mAnimatedBackgroundIndex = (mAnimatedBackgroundIndex + 1) % currentResources.length;
            mLauncherBackgroundNext.setImageResource(currentResources[mAnimatedBackgroundIndex]);
            mLauncherBackgroundNext.setScaleX(1.04f);
            mLauncherBackgroundNext.setScaleY(1.04f);
            mLauncherBackgroundNext.setAlpha(0f);
            mLauncherBackgroundNext.setVisibility(View.VISIBLE);
            mLauncherBackgroundNext.animate()
                    .alpha(1f)
                    .scaleX(1.1f)
                    .scaleY(1.1f)
                    .setDuration(1200)
                    .withEndAction(() -> {
                        mLauncherBackground.setImageResource(currentResources[mAnimatedBackgroundIndex]);
                        mLauncherBackground.setScaleX(1.04f);
                        mLauncherBackground.setScaleY(1.04f);
                        mLauncherBackground.animate()
                                .scaleX(1.1f)
                                .scaleY(1.1f)
                                .setDuration(7600)
                                .start();
                        mLauncherBackgroundNext.setVisibility(View.GONE);
                        mLauncherBackgroundNext.setAlpha(0f);
                    })
                    .start();
            mBackgroundAnimationHandler.postDelayed(mBackgroundAnimationRunnable, 8200);
        };
        mBackgroundAnimationHandler.postDelayed(mBackgroundAnimationRunnable, 8200);
    }

    private void stopAnimatedBackground() {
        if (mBackgroundAnimationRunnable != null) {
            mBackgroundAnimationHandler.removeCallbacks(mBackgroundAnimationRunnable);
            mBackgroundAnimationRunnable = null;
        }
        if (mLauncherBackground != null) {
            mLauncherBackground.animate().cancel();
            mLauncherBackground.setScaleX(1f);
            mLauncherBackground.setScaleY(1f);
            mLauncherBackground.setAlpha(1f);
        }
        if (mLauncherBackgroundNext != null) {
            mLauncherBackgroundNext.animate().cancel();
            mLauncherBackgroundNext.setScaleX(1f);
            mLauncherBackgroundNext.setScaleY(1f);
            mLauncherBackgroundNext.setAlpha(0f);
        }
    }

    private CharSequence getPanelTitle(@NonNull Fragment fragment) {
        if (fragment instanceof net.kdt.pojavlaunch.fragments.HorizonInstallFragment) {
            return getString(R.string.horizon_title);
        }
        if (fragment instanceof DownloadCenterFragment) {
            return getString(R.string.download_panel_title);
        }
        if (fragment instanceof DownloadVersionSelectorFragment
                || fragment instanceof VanillaInstallFragment
                || fragment instanceof FabricInstallFragment
                || fragment instanceof QuiltInstallFragment
                || fragment instanceof ForgeInstallFragment
                || fragment instanceof OptiFineInstallFragment
                || fragment instanceof NeoForgeInstallFragment
                || fragment instanceof ModVersionListFragment
                || fragment instanceof FabriclikeInstallFragment) {
            return getString(R.string.download_action_versions_title);
        }
        if (fragment instanceof SearchModFragment) {
            return getSearchPanelTitle(fragment.getArguments());
        }
        if (fragment instanceof LogViewerFragment) {
            return getString(R.string.log_viewer_title);
        }
        if (fragment instanceof RuntimeManagerFragment) {
            return getString(R.string.multirt_config_title);
        }
        if (fragment instanceof BackgroundSettingsFragment) {
            return getString(R.string.battly_background_settings_title);
        }
        if (fragment instanceof BattlyPlusFragment) {
            return getString(R.string.battly_plus_title);
        }
        if (fragment instanceof BattlyWorldsFragment) {
            return getString(R.string.battlyworlds_title);
        }
        if (fragment instanceof BattlyIconSettingsFragment) {
            return getString(R.string.battly_plus_app_icon_title);
        }
        if (fragment instanceof ControlHubFragment) {
            return getString(R.string.control_hub_title);
        }
        if (fragment instanceof CreditsFragment) {
            return getString(R.string.launcher_open_credits);
        }
        if (fragment instanceof SelectAuthFragment
                || fragment instanceof MicrosoftLoginFragment
                || fragment instanceof LocalLoginFragment
                || fragment instanceof BattlyLoginFragment) {
            return getString(R.string.account_manager_title);
        }
        if (fragment instanceof ProfileEditorFragment) {
            return getString(R.string.profile_editor_title);
        }
        if (fragment instanceof ProfileTypeSelectFragment || fragment instanceof ModpackCreateFragment) {
            return getString(R.string.profile_manager_title);
        }
        if (fragment instanceof LauncherPreferenceVideoFragment) {
            return getString(R.string.preference_video_title);
        }
        if (fragment instanceof net.kdt.pojavlaunch.prefs.screens.LauncherPreferencePeripheralFragment) {
            return getString(R.string.peripheral_title);
        }
        if (fragment instanceof LauncherPreferenceControlFragment) {
            return getString(R.string.preference_control_title);
        }
        if (fragment instanceof LauncherPreferenceJavaFragment) {
            return getString(R.string.preference_java_title);
        }
        if (fragment instanceof LauncherPreferenceMiscellaneousFragment) {
            return getString(R.string.preference_misc_title);
        }
        if (fragment instanceof LauncherPreferenceExperimentalFragment) {
            return getString(R.string.preference_experimental_title);
        }
        if (fragment instanceof LauncherPreferenceRendererSettingsFragment) {
            return getString(R.string.mcl_setting_title_renderer_settings);
        }
        if (fragment instanceof BattlySkinManagerFragment) {
            return getString(R.string.battly_appearance_title);
        }
        if (fragment instanceof BattlySocialFragment) {
            return getString(R.string.battly_social_title);
        }
        if (fragment instanceof BattlyFileManagerFragment) {
            return getString(R.string.battly_files_title);
        }
        if (fragment instanceof LauncherPreferenceFragment) {
            return getString(R.string.settings_panel_title);
        }
        if (fragment instanceof GamepadMapperFragment) {
            return getString(R.string.mcl_option_customcontrol);
        }
        return getString(R.string.launcher_nav_workspace);
    }

    private CharSequence getSearchPanelTitle(Bundle arguments) {
        int contentType = arguments == null
                ? SearchFilters.TYPE_MODPACK
                : arguments.getInt(SearchModFragment.ARG_CONTENT_TYPE, SearchFilters.TYPE_MODPACK);
        switch (contentType) {
            case SearchFilters.TYPE_MOD:
                return getString(R.string.download_action_browse_mods_title);
            case SearchFilters.TYPE_RESOURCEPACK:
                return getString(R.string.download_action_browse_resourcepacks_title);
            case SearchFilters.TYPE_SHADER:
                return getString(R.string.download_action_browse_shaders_title);
            case SearchFilters.TYPE_DATAPACK:
                return getString(R.string.download_action_browse_datapacks_title);
            case SearchFilters.TYPE_WORLD:
                return getString(R.string.download_action_browse_worlds_title);
            case SearchFilters.TYPE_MODPACK:
            default:
                return getString(R.string.download_action_browse_modpacks_title);
        }
    }

    public void showMainMenuProgress() {
        Tools.backToMainMenu(this);
        mProgressLayout.post(() -> mProgressLayout.setExpanded(true));
    }

    public void refreshHomeProfileUi() {
        Fragment fragment = getSupportFragmentManager().findFragmentById(R.id.container_fragment);
        if (fragment instanceof MainMenuFragment) {
            ((MainMenuFragment) fragment).refreshLauncherProfileUi();
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
