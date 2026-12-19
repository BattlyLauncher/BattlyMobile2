package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ModCompatibilityAnalyzerTest {
    @Test public void identifiesReportedModAbiFailuresWithoutBlamingLwjgl() {
        ModCompatibilityAnalyzer.Analysis despawn = ModCompatibilityAnalyzer.analyze(
                "IncompatibleClassChangeError: Expecting non-static method net.minecraft.class_1309.method_32326 "
                + "at net.minecraft.class_1308.handler$bhk000$letmedespawn$equipLootStack");
        assertTrue(despawn.detected);
        assertTrue(despawn.summary.contains("Let Me Despawn"));
        ModCompatibilityAnalyzer.Analysis cloth = ModCompatibilityAnalyzer.analyze(
                "NoSuchMethodError: net.minecraft.class_342.method_1870(boolean) "
                + "at me.shedaniel.clothconfig2.gui.entries.AbstractTextFieldListListEntry");
        assertTrue(cloth.detected);
        assertTrue(cloth.summary.contains("Cloth Config"));
        assertFalse(ModCompatibilityAnalyzer.analyze("Loading letmedespawn and cloth-config").detected);
    }

    @Test public void identifiesSodiumVulkanConflictOnlyWhenMixinActuallyFails() {
        String mods = "sodium.mixins.json features.shader.uniform.ShaderProgramMixin "
                + "net.vulkanmod.mixin.render.ShaderInstanceM";
        assertFalse(ModCompatibilityAnalyzer.analyze(mods).detected);
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(
                "InvalidInjectionException: cannot inject into method merged by " + mods);
        assertTrue(result.detected);
        assertTrue(result.summary.contains("VulkanMod"));
        assertTrue(result.solution.contains("not the Vulkan renderer"));
    }

    @Test public void identifiesDuplicateLwjglModules() {
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(
                "java.lang.module.ResolutionException: Modules org.lwjglx and org.lwjgl export package org.lwjgl to module listenablefuture");
        assertTrue(result.detected);
        assertTrue(result.summary.contains("Two LWJGL"));
        assertTrue(result.solution.contains("Repair"));
    }

    @Test public void identifiesWrongMinecraftGenerationWithoutChangingMods() {
        String failure = "InvalidModFileException: The configuration path [accessTransformers] is invalid. "
                + "I wasn't expecting a multi-object list (dynamic-fps-3.11.4-minecraft-1.20.0-forge.jar)";
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze("Minecraft=26.2\n" + failure);
        assertTrue(result.detected);
        assertTrue(result.summary.contains("1.20.x"));
        assertTrue(result.solution.contains("Do not edit"));
        assertFalse(ModCompatibilityAnalyzer.analyze("Minecraft=1.20.1\n" + failure).summary.contains("Minecraft 26.x"));
    }

    @org.junit.Test
    public void desktopNativeFailuresGetActionableDiagnostics() {
        org.junit.Assert.assertTrue(ModCompatibilityAnalyzer.analyze(
                "net.hnt3r.utils.HunterProtection kernel32 UnsatisfiedLinkError").summary.contains("Windows"));
        org.junit.Assert.assertTrue(ModCompatibilityAnalyzer.analyze(
                "de.maxhenkel.voicechat libopus4j libm.so.6 UnsatisfiedLinkError").summary.contains("desktop"));
        org.junit.Assert.assertTrue(ModCompatibilityAnalyzer.analyze(
                "morecosmetics java.awt.Component.initIDs UnsatisfiedLinkError").summary.contains("debug console"));
        org.junit.Assert.assertFalse(ModCompatibilityAnalyzer.analyze(
                "Renderer: opengles3_krypton").detected);
    }

    @Test
    public void identifiesKryptonE4mcRedirectConflictInsteadOfControlify() {
        String log = "Loading Minecraft 1.21.1 with Fabric Loader 0.19.3\n"
                + "\t- controlify 3.0.0+lts+1.21.1-fabric\n"
                + "\t- e4mc 6.1.1\n"
                + "\t- krypton 0.2.8\n"
                + "@Redirect conflict. Skipping krypton.mixins.json from mod krypton, "
                + "already redirected by e4mc.mixins.json from mod e4mc\n"
                + "Could not execute entrypoint provided by controlify\n";

        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);

        assertTrue(result.detected);
        assertEquals("Fabric", result.loader);
        assertEquals("krypton", result.issues.get(0).modId);
        assertTrue(result.summary.contains("Krypton and e4mc"));
    }

    @Test
    public void identifiesOptifineEmbeddiumRendererConflict() {
        String log = "OptiFineTransformationService.initialize\n"
                + "Found mod file embeddium-0.3.31+mc1.20.1.jar\n"
                + "InjectionError: Critical injection failure in embeddium.mixins.json";

        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);

        assertTrue(result.detected);
        assertTrue(result.summary.contains("OptiFine and Embeddium"));
        assertEquals("Forge", result.loader);
    }

    @Test public void missingOptionalOptifineClassesAreNotAnInstalledMod() {
        String log = "Found mod file embeddium-0.3.31+mc1.20.1.jar\n"
                + "embeddium.mixins.json\n"
                + "Error loading class: net/optifine/shaders/Shaders (java.lang.ClassNotFoundException: net.optifine.shaders.Shaders)\n";
        assertFalse(ModCompatibilityAnalyzer.analyze(log).detected);
    }

    @Test public void reportsMissingPackContentBeforeTheFabricDesktopErrorWindow() {
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(
                "java.lang.UnsatisfiedLinkError: 'void java.awt.Insets.initIDs()'\n"
                        + "at toni.missingmodschecker.MissingModsWindow.open(MissingModsWindow.java:36)\n"
                        + "at net.fabricmc.loader.impl.gui.FabricGuiEntry.open(FabricGuiEntry.java:17)");
        assertTrue(result.summary.contains("Missing Mods Checker"));
        assertTrue(result.solution.contains("missing_mods_checker.json"));
    }

    @Test public void physxConstructionFailureTakesPriorityOverMissingTexturesAndResourceLookup() {
        String log = "Failed loading native PhysX libraries for platform LINUX\n"
                + "Caused by: java.lang.UnsatisfiedLinkError: libPhysXJniBindings_64.so: library libstdc++.so.6 not found\n"
                + "Cowardly refusing to send event to a broken mod state\n"
                + "NullPointerException: net.minecraftforge.resource.ResourcePackLoader.modResourcePacks is null\n"
                + "at org.embeddedt.embeddium.gui.frame.tab.TabHeaderWidget.<init>\n";
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);
        assertTrue(result.detected);
        assertTrue(result.summary.startsWith("Physics Mod"));
        assertTrue(result.solution.contains("compatibility addon"));
        assertTrue(result.primaryExcerpt.contains("libstdc++.so.6"));
        assertTrue(result.issues.isEmpty());
    }

    @Test public void identifiesActualEmbeddiumResourcePackCrashDespiteOptionalOptifineWarnings() {
        String log = "embeddium.mixins.json\nClassNotFoundException: net.optifine.shaders.Shaders\n"
                + "Caused by: java.lang.NullPointerException: Cannot invoke java.util.Map.get(Object) because "
                + "net.minecraftforge.resource.ResourcePackLoader.modResourcePacks is null\n"
                + "at org.embeddedt.embeddium.gui.frame.tab.TabHeaderWidget.<init>(TabHeaderWidget.java:44)";
        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);
        assertTrue(result.detected);
        assertTrue(result.summary.contains("resource"));
        assertFalse(result.summary.contains("OptiFine"));
        assertTrue(result.issues.isEmpty());
    }
    @Test
    public void identifiesMixinModsAndHidesSecondaryAwtFailure() {
        String log = "Loading Minecraft 26.2 with Fabric Loader 0.19.3\n"
                + "\t- sodium 0.9.1+mc26.1.2\n"
                + "Mixin apply for mod sodium failed: InvalidInjectionException\n"
                + "java.lang.UnsatisfiedLinkError: 'void java.awt.Insets.initIDs()'";

        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);

        assertTrue(result.detected);
        assertEquals("sodium", result.issues.get(0).modId);
        assertEquals("0.9.1+mc26.1.2", result.issues.get(0).installedVersion);
        assertFalse(result.primaryExcerpt.contains("Insets.initIDs"));
    }

    @Test
    public void explainsOutdatedQuiltLoaderForJava25Bytecode() {
        String log = "Loading Minecraft 26.1.2 with Quilt Loader 0.24.0\n"
                + "IllegalArgumentException: Unsupported class file major version 69";

        ModCompatibilityAnalyzer.Analysis result = ModCompatibilityAnalyzer.analyze(log);

        assertTrue(result.detected);
        assertEquals("Quilt", result.loader);
        assertTrue(result.summary.contains("Quilt 0.24.0"));
        assertTrue(result.summary.contains("Java 25"));
        assertTrue(result.solution.contains("newer Quilt"));
    }
}
