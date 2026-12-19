package net.kdt.pojavlaunch.modloaders;

import android.content.Context;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.Logger;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.FileUtils;
import net.kdt.pojavlaunch.value.DependentLibrary;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.commons.io.IOUtils;

public class ForgeInstaller {
    private ForgeInstaller() {
    }

    public static synchronized String install(Context context, File installerJar, boolean createProfile) throws IOException {
        long startedAt = System.currentTimeMillis();
        File workspace = ModloaderInstallUtils.createWorkspace("forge");
        extractInstallerEntry(installerJar, workspace, "install_profile.json", true);
        extractInstallerEntry(installerJar, workspace, "version.json", false);

        File installProfileFile = new File(workspace, "install_profile.json");
        if (!installProfileFile.isFile()) {
            throw new IOException("Forge installer is missing install_profile.json");
        }

        JsonObject installProfile = JsonParser.parseString(Tools.read(installProfileFile)).getAsJsonObject();
        boolean isNewInstaller = installProfile.has("spec") || new File(workspace, "version.json").isFile();
        if (!isNewInstaller) {
            JsonObject install = installProfile.getAsJsonObject("install");
            if (install == null || !install.has("filePath")) {
                throw new IOException("Forge installer has incomplete legacy metadata");
            }
            extractInstallerEntry(installerJar, workspace, install.get("filePath").getAsString(), true);
        }
        String versionId = isNewInstaller
                ? installNewForge(context, installerJar, workspace, installProfile)
                : installOldForge(context, workspace, installProfile);

        if (createProfile) {
            ModloaderInstallUtils.upsertProfile("Forge", versionId, "forge", null);
        }
        Logger.appendToLog("Forge installer: completed " + versionId + " in "
                + (System.currentTimeMillis() - startedAt) + " ms");
        return versionId;
    }

    private static void extractInstallerEntry(File installerJar, File workspace,
                                              String entryName, boolean required) throws IOException {
        try (ZipFile zipFile = new ZipFile(installerJar)) {
            ZipEntry entry = zipFile.getEntry(entryName);
            if (entry == null) {
                if (required) throw new IOException("Forge installer is missing " + entryName);
                return;
            }
            File target = new File(workspace, entryName);
            FileUtils.ensureParentDirectory(target);
            try (InputStream input = zipFile.getInputStream(entry);
                 FileOutputStream output = new FileOutputStream(target)) {
                IOUtils.copy(input, output);
            }
        }
    }

    private static String installOldForge(Context context, File workspace,
                                          JsonObject installProfile) throws IOException {
        JsonObject install = installProfile.getAsJsonObject("install");
        JsonObject versionInfo = installProfile.getAsJsonObject("versionInfo");
        JMinecraftVersionList.Version forgeVersion = Tools.GLOBAL_GSON.fromJson(versionInfo, JMinecraftVersionList.Version.class);
        if (forgeVersion == null || !Tools.isValidString(forgeVersion.id)) {
            throw new IOException("Forge installer returned an invalid versionInfo");
        }

        String installArtifactPath = ModloaderInstallUtils.artifactPathFromDescriptor(install.get("path").getAsString());
        ModloaderInstallUtils.downloadLibraries(context, installArtifactPath, forgeVersion.libraries);

        File sourceJar = new File(workspace, install.get("filePath").getAsString());
        File targetJar = new File(Tools.DIR_HOME_LIBRARY, installArtifactPath);
        FileUtils.ensureParentDirectory(targetJar);
        org.apache.commons.io.FileUtils.copyFile(sourceJar, targetJar);
        ModloaderInstallUtils.writeVersionJson(forgeVersion.id, versionInfo.toString());
        return forgeVersion.id;
    }

    private static String installNewForge(Context context, File installerJar, File workspace,
                                          JsonObject installProfile) throws IOException {
        File versionJsonFile = new File(workspace, "version.json");
        if (!versionJsonFile.isFile()) {
            throw new IOException("Forge installer is missing version.json");
        }

        String versionJson = Tools.read(versionJsonFile);
        JMinecraftVersionList.Version forgeVersion = Tools.GLOBAL_GSON.fromJson(versionJson, JMinecraftVersionList.Version.class);
        if (forgeVersion == null || !Tools.isValidString(forgeVersion.id)) {
            throw new IOException("Forge installer returned an invalid version.json");
        }

        boolean keepMetadata = false;
        try {
            ForgeInstallationValidator.Status existing = ForgeInstallationValidator.inspect(
                    new File(Tools.DIR_GAME_NEW), forgeVersion.id);
            keepMetadata = existing.forge && existing.forgeCoordinate != null;
            if (keepMetadata && existing.complete) {
                Logger.appendToLog("Forge installer: existing installation is complete, skipping processors");
                return forgeVersion.id;
            }
        } catch (IOException ignored) {
            // Continue with processors when the installation is absent or incomplete.
        }

        ModloaderInstallUtils.ensureMinecraftDirectory(context);
        DependentLibrary[] profileLibraries = installProfile.has("libraries")
                && installProfile.get("libraries").isJsonArray()
                ? Tools.GLOBAL_GSON.fromJson(installProfile.get("libraries"), DependentLibrary[].class)
                : null;
        long prefetchStartedAt = System.currentTimeMillis();
        ModloaderInstallUtils.downloadLibraries(context, null,
                forgeVersion.libraries, profileLibraries);
        Logger.appendToLog("Forge installer: library prefetch completed in "
                + (System.currentTimeMillis() - prefetchStartedAt) + " ms");

        File game = new File(Tools.DIR_GAME_NEW);
        JsonObject metadata = JsonParser.parseString(versionJson).getAsJsonObject();
        ForgeInstallationValidator.Status expected = ForgeInstallationValidator.inspectJson(game, metadata, Tools.DIR_CACHE);
        if (expected.forge && expected.complete) {
            // Only metadata or a downloadable library was damaged; no processing is needed.
            if (!keepMetadata) ForgeProcessorWorkspace.writeMetadata(forgeVersion.id, versionJson);
            return forgeVersion.id;
        }
        String runtimeName = ModloaderInstallUtils.selectRuntimeForJar(installerJar, 8);
        if (runtimeName == null) throw new IOException("No compatible runtime found for Forge installer");

        JsonObject data = installProfile.getAsJsonObject("data");
        boolean isolated = !expected.generated.isEmpty() && data != null && data.has("MC_SRG")
                && data.has("MC_EXTRA") && data.has("PATCHED");
        File destination = isolated ? new File(workspace, "client") : game;
        try {
            if (isolated) {
                ForgeProcessorWorkspace.prepare(context, destination, forgeVersion.inheritsFrom,
                        forgeVersion.libraries, profileLibraries);
            }
            runProcessors(context, installerJar, workspace, runtimeName, destination, metadata);
            if (isolated) ForgeProcessorWorkspace.publish(destination, game, expected, data);
            if (!keepMetadata) ForgeProcessorWorkspace.writeMetadata(forgeVersion.id, versionJson);
            ForgeInstallationValidator.assertComplete(game, forgeVersion.id);
        } finally {
            if (isolated) org.apache.commons.io.FileUtils.deleteQuietly(destination);
        }
        return forgeVersion.id;
    }

    private static void runProcessors(Context context, File installerJar, File workspace,
                                      String runtimeName, File destination, JsonObject metadata) throws IOException {
        IOException officialInstallerFailure = null;
        long officialStartedAt = System.currentTimeMillis();
        try {
            HeadlessInstallerRunner.run(context.getApplicationContext(), runtimeName, workspace,
                    officialInstallerCommands(installerJar, destination));
            Logger.appendToLog("Forge installer: official processors completed in "
                    + (System.currentTimeMillis() - officialStartedAt) + " ms");
        } catch (IOException exception) {
            officialInstallerFailure = exception;
            Logger.appendToLog("Warning: Official Forge CLI failed, retrying with compatibility bootstrapper: "
                    + exception.getMessage());
        }

        try {
            ForgeInstallationValidator.assertComplete(destination, metadata);
        } catch (IOException incompleteInstallation) {
            try {
                long fallbackStartedAt = System.currentTimeMillis();
                HeadlessInstallerRunner.run(context.getApplicationContext(), runtimeName, workspace,
                        compatibilityInstallerCommands(context, installerJar, destination));
                Logger.appendToLog("Forge installer: compatibility processors completed in "
                        + (System.currentTimeMillis() - fallbackStartedAt) + " ms");
                ForgeInstallationValidator.assertComplete(destination, metadata);
            } catch (IOException compatibilityFailure) {
                if (officialInstallerFailure != null) {
                    compatibilityFailure.addSuppressed(officialInstallerFailure);
                }
                compatibilityFailure.addSuppressed(incompleteInstallation);
                throw compatibilityFailure;
            }
        }
    }

    private static ArrayList<String> officialInstallerCommands(File installerJar, File destination) {
        ArrayList<String> commands = baseInstallerCommands();
        commands.add("-classpath");
        commands.add(installerJar.getAbsolutePath());
        commands.add("net.minecraftforge.installer.SimpleInstaller");
        commands.add("--installClient");
        commands.add(destination.getAbsolutePath());
        return commands;
    }

    private static ArrayList<String> compatibilityInstallerCommands(Context context, File installerJar, File destination)
            throws IOException {
        ArrayList<String> commands = baseInstallerCommands();
        commands.add("-classpath");
        commands.add(ModloaderInstallUtils.ensureForgeBootstrapper(context)
                + ":" + installerJar.getAbsolutePath());
        commands.add("com.bangbang93.ForgeInstaller");
        commands.add(destination.getAbsolutePath());
        return commands;
    }

    private static ArrayList<String> baseInstallerCommands() {
        ArrayList<String> commands = new ArrayList<>();
        commands.add("-Djava.io.tmpdir=" + Tools.DIR_CACHE.getAbsolutePath());
        commands.add("-Dos.name=Linux");
        commands.add("-XX:ActiveProcessorCount=" + Math.min(8,
                Math.max(2, Runtime.getRuntime().availableProcessors())));
        return commands;
    }
}
