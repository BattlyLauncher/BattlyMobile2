package net.kdt.pojavlaunch;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import java.io.File;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

/** Debug-only, isolated profile for game compatibility tests. */
public final class CompatibilityProbeActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String forgeId = "1.20.1-forge-47.4.29";
        String regression = getIntent().getStringExtra("regression");
        boolean forge = forgeId.equals(regression);
        boolean crashAssistant = "fabric-loader-0.19.5-26.3".equals(regression);
        boolean glfwProbe = crashAssistant || "26.1".equals(regression) || "26.3-snapshot-7".equals(regression);
        boolean horror = "1.19.2-forge-43.5.2".equals(regression);
        boolean physicsPack = horror || "1.20.1-forge-47.4.10".equals(regression);
        boolean pixelmon = "neoforge-21.1.248".equals(regression);
        boolean fabric264 = "fabric-loader-0.20.1-26.4".equals(regression);
        boolean packProbe = physicsPack || pixelmon || fabric264 || "fabric-loader-0.19.3-1.20.1".equals(regression);
        boolean physics = packProbe && getIntent().getBooleanExtra("physics", false);
        String key = packProbe ? "93702dde-194b-457a-a7a2-c5ead1f73560"
                : glfwProbe ? "3017a263-0019-4511-8113-a44260000343"
                : forge ? "6dab0073-0052-4622-954e-87c96e046729" : "5cd1faae-e5af-4a22-a18a-d535ee425555";
        if (getIntent().getBooleanExtra("restore", false)) {
            int previousAllocation = getPreferences(MODE_PRIVATE).getInt("previousAllocation", -1);
            if (previousAllocation >= 0) {
                LauncherPreferences.DEFAULT_PREF.edit().putInt("allocation", previousAllocation).commit();
                getPreferences(MODE_PRIVATE).edit().remove("previousAllocation").commit();
            }
            String previous = getPreferences(MODE_PRIVATE).getString("previousProfile", null);
            if (previous != null) LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, previous).commit();
            if (forge || glfwProbe || packProbe) {
                LauncherProfiles.load();
                LauncherProfiles.mainProfileJson.profiles.remove(key);
                LauncherProfiles.write();
            }
            finish();
            return;
        }
        String previous = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        if (!key.equals(previous)) getPreferences(MODE_PRIVATE).edit().putString("previousProfile", previous).commit();
        LauncherProfiles.load();
        boolean modernFps = getIntent().getBooleanExtra("modernFps", false);
        String snapshot = getIntent().getStringExtra("snapshot");
        boolean modernSnapshot = modernFps && snapshot != null && snapshot.matches("26\\.4(?:-rc-[0-9]+)?");
        boolean sodium = modernSnapshot && "26.4".equals(snapshot)
                && getIntent().getBooleanExtra("sodium", false);
        boolean olderVanilla = "26.2".equals(regression) || "1.8.9".equals(regression)
                || "1.20.1".equals(regression) || "1.21.11".equals(regression);
        int javaVersion = "1.8.9".equals(regression) ? 8
                : "1.20.1".equals(regression) ? 17
                : "1.21.11".equals(regression) || pixelmon ? 21
                : modernFps || olderVanilla || glfwProbe || fabric264 ? 25 : 17;
        boolean resourcePack = getIntent().getBooleanExtra("resourcePack", false);
        MinecraftProfile profile = MinecraftProfile.createTemplate();
        profile.name = "Chloride and JEI QA";
        profile.battlyInstanceId = key;
        profile.lastVersionId = modernFps ? "26.3" : "1.20.1-forge-47.4.23";
        if (modernSnapshot) profile.lastVersionId = snapshot;
        if (sodium) profile.lastVersionId = "fabric-loader-0.20.1-26.4";
        profile.javaDir = "battly://jre-" + javaVersion;
        if (resourcePack) profile.lastVersionId = "1.20.1-forge-47.4.10";
        profile.javaArgs = "-Xmx1024M -Dfml.earlyprogresswindow=false";
        profile.pojavRendererName = modernSnapshot && getIntent().getBooleanExtra("ltw", false)
                ? "opengles3_ltw" : "opengles_mobileglues";
        profile.gameDir = new File(Tools.DIR_GAME_HOME, modernFps ? "compatibility-qa/fps-modern" : "compatibility-qa/forge-jei").getAbsolutePath();
        if (modernSnapshot) profile.gameDir = new File(Tools.DIR_GAME_HOME,
                "compatibility-qa/" + snapshot + (sodium ? "-sodium" : "")).getAbsolutePath();
        boolean packHeap = packProbe && getIntent().getBooleanExtra("packHeap", false);
        if (physics || packHeap || resourcePack || glfwProbe || (forge && getIntent().getBooleanExtra("extraHeap", false))) {
            if (!getPreferences(MODE_PRIVATE).contains("previousAllocation")) {
                getPreferences(MODE_PRIVATE).edit().putInt("previousAllocation",
                        LauncherPreferences.DEFAULT_PREF.getInt("allocation", LauncherPreferences.PREF_RAM_ALLOCATION)).commit();
            }
            LauncherPreferences.DEFAULT_PREF.edit().putInt("allocation", horror ? 4096 : physics ? 2048 : packHeap ? 5000 : forge ? 768 : 3072).commit();
        }
        if (resourcePack) {
            profile.name = "Resource pack menu QA";
            profile.gameDir = new File(Tools.DIR_GAME_HOME, "compatibility-qa/resourcepack").getAbsolutePath();
            profile.javaArgs = "-Xmx2048M -Dfml.earlyprogresswindow=false";
        }
        if (olderVanilla) {
            profile.lastVersionId = regression;
            profile.gameDir = new File(Tools.DIR_GAME_HOME, "compatibility-qa/" + regression).getAbsolutePath();
            if ("1.8.9".equals(regression)) profile.pojavRendererName = "opengles2";
        }
        if (forge) {
            profile.lastVersionId = forgeId;
            profile.name = "Forge repair QA";
            profile.gameDir = new File(Tools.DIR_GAME_HOME, "compatibility-qa/forge-4729").getAbsolutePath();
            profile.javaArgs = "-Dorg.lwjgl.util.DebugLoader=true -Dorg.lwjgl.util.Debug=true";
        }
        if (glfwProbe) {
            profile.lastVersionId = regression;
            profile.name = crashAssistant ? "Fabric 26.3 Crash Assistant QA" : "GLFW QA " + regression;
            profile.gameDir = new File(Tools.DIR_GAME_HOME,
                    "compatibility-qa/glfw-" + (crashAssistant ? "263" : regression)).getAbsolutePath();
            profile.javaArgs = "-Dorg.lwjgl.util.DebugLoader=true";
        }
        if (packProbe) {
            profile.lastVersionId = regression;
            profile.name = pixelmon ? "Pixelmon 9.4.4 QA" : physicsPack ? "Physics Mod QA" : "Missing Mods Checker QA";
            profile.gameDir = new File(Tools.DIR_GAME_HOME, "compatibility-qa/"
                    + (pixelmon ? "pixelmo-944" : physicsPack ? "physics-3014" : "missing-mods-101")).getAbsolutePath();
            profile.javaArgs = "";
            if (physics || fabric264 || horror) {
                profile.name = "Physics Mod QA " + regression;
                profile.gameDir = new File(Tools.DIR_GAME_HOME, "compatibility-qa/physx-" + regression).getAbsolutePath();
            }
        }
        LauncherProfiles.mainProfileJson.profiles.put(key, profile);
        LauncherProfiles.write();
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, key).commit();
        if (packProbe) {
            // Enter through the launcher so the normal prelaunch checks and confirmation run.
            startActivity(new Intent(this, LauncherActivity.class));
            finish();
            return;
        }
        if ((modernFps || olderVanilla || forge || glfwProbe) && getIntent().getBooleanExtra("prepare", false)) {
            android.widget.TextView status = new android.widget.TextView(this);
            status.setText("Preparing isolated Minecraft " + profile.lastVersionId + " QA profile");
            setContentView(status);
            PojavApplication.sExecutorService.execute(() -> {
                try {
                    if (PojavProfile.getCurrentProfileName(this).isEmpty()) {
                        net.kdt.pojavlaunch.value.MinecraftAccount account = new net.kdt.pojavlaunch.value.MinecraftAccount();
                        account.username = "BattlyInputQA";
                        account.save();
                        PojavProfile.setCurrentProfile(this, account.username);
                    }
                    net.kdt.pojavlaunch.tasks.AsyncAssetManager.unpackComponents(this);
                    Tools.copyAssetFile(this, "default.json", new File(Tools.DIR_GAME_HOME, "controlmap").getAbsolutePath(), false);
                    net.kdt.pojavlaunch.utils.JREAutoDownloader.downloadAndExtractJRE(javaVersion);
                    if (forge && !new File(Tools.DIR_HOME_VERSION, forgeId + "/" + forgeId + ".json").isFile()) {
                        File installer = new File(Tools.DIR_CACHE, "forge-1.20.1-47.4.29-installer.jar");
                        net.kdt.pojavlaunch.utils.DownloadUtils.downloadFile(
                                net.kdt.pojavlaunch.modloaders.ForgeUtils.getInstallerUrl("1.20.1-47.4.29"), installer);
                        net.kdt.pojavlaunch.modloaders.ForgeInstaller.install(this, installer, false);
                    }
                    new net.kdt.pojavlaunch.tasks.AsyncVersionList().getVersionList(versions -> {
                    net.kdt.pojavlaunch.extra.ExtraCore.setValue(
                            net.kdt.pojavlaunch.extra.ExtraConstants.RELEASE_TABLE, versions);
                    new net.kdt.pojavlaunch.tasks.MinecraftDownloader().start(this, null, profile.lastVersionId,
                            new net.kdt.pojavlaunch.tasks.AsyncMinecraftDownloader.DoneListener() {
                        public void onDownloadDone() {
                            runOnUiThread(() -> startActivity(new Intent(CompatibilityProbeActivity.this, MainActivity.class)
                                    .putExtra(MainActivity.INTENT_MINECRAFT_VERSION, profile.lastVersionId)));
                        }
                        public void onDownloadFailed(Throwable error) {
                            android.util.Log.e("CompatibilityQA", "Preparation failed", error);
                            runOnUiThread(() -> status.setText(error.toString()));
                        }
                    });
                    }, false);
                } catch (Throwable error) {
                    android.util.Log.e("CompatibilityQA", "Preparation failed", error);
                    runOnUiThread(() -> status.setText(error.toString()));
                }
            });
            return;
        }
        startActivity(new Intent(this, MainActivity.class)
                .putExtra(MainActivity.INTENT_MINECRAFT_VERSION, profile.lastVersionId));
    }
}
