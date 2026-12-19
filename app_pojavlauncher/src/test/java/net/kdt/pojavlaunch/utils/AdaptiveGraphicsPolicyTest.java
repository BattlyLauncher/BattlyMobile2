package net.kdt.pojavlaunch.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AdaptiveGraphicsPolicyTest {
    @Test
    public void manuallySelectedKryptonIsKeptForOpen4esShaders() {
        String krypton = "opengles3_krypton";
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "auto", "Adreno 650", true, true, false, false, 8192, 100, false,
                krypton, Arrays.asList(krypton, "opengles_mobileglues"),
                Collections.emptyList()).decide();
        assertEquals(krypton, decision.rendererId);
    }
    private static final String MOBILE_GLUES = "opengles_mobileglues";
    private static final String FREEDRENO = "opengles3_desktopgl_freedreno";
    private static final String KOPPER = "opengles3_desktopgl_zink_kopper";
    private static final String LTW = "opengles3_ltw";

    @Test
    public void adrenoSixWithShadersPrefersFreedreno() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "auto", "Adreno (TM) 640", true, true, false, 8192, 100,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(FREEDRENO, decision.rendererId);
        assertEquals(75, decision.resolutionPercent);
        assertTrue(decision.enableSustainedPerformance);
    }

    @Test
    public void adrenoSevenAvoidsAutomaticFreedreno() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "auto", "Qualcomm Adreno 740", true, true, false, 12288, 100,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(MOBILE_GLUES, decision.rendererId);
    }

    @Test
    public void desktopRequiredVersionKeepsMobileGluesFirst() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "performance", "Adreno (TM) 650", true, true, true, 8192, 90,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(MOBILE_GLUES, decision.rendererId);
        assertEquals(60, decision.resolutionPercent);
    }

    @Test
    public void maliNeverSelectsFreedreno() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "balanced", "ARM Mali-G78", true, true, false, 6144, 100,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(MOBILE_GLUES, decision.rendererId);
        assertEquals(72, decision.resolutionPercent);
    }

    @Test
    public void qualityDoesNotReduceUserResolution() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "quality", "Adreno (TM) 640", true, true, false, 8192, 88,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(88, decision.resolutionPercent);
    }

    @Test
    public void inactiveShadersLeaveScaleAndSustainedModeUntouched() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "auto", "Adreno (TM) 640", false, true, false, 4096, 93,
                Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER));

        assertEquals(MOBILE_GLUES, decision.rendererId);
        assertEquals(93, decision.resolutionPercent);
        assertFalse(decision.enableSustainedPerformance);
    }

    @Test
    public void lowMemoryAutoProfileReducesResolutionWithoutShaders() {
        AdaptiveGraphicsPolicy.Decision decision = decide(
                "auto", "PowerVR Rogue GE8300", false, true, false, 1794, 75,
                Arrays.asList(MOBILE_GLUES, KOPPER));

        assertEquals(MOBILE_GLUES, decision.rendererId);
        assertEquals(60, decision.resolutionPercent);
        assertTrue(decision.enableSustainedPerformance);
        assertTrue(decision.adapted);
    }

    @Test
    public void lowMemory32BitModernMinecraftUsesLtwWhenAvailable() {
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "auto", "PowerVR Rogue GE8300", false, true, false, true,
                1794, 75, false, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, LTW),
                Collections.emptyList()).decide();

        assertEquals(LTW, decision.rendererId);
        assertEquals(60, decision.resolutionPercent);
        assertTrue(decision.enableSustainedPerformance);
        assertTrue(decision.adapted);
    }

    @Test
    public void threeGbArm32ReducesStartupPressureEvenIfLtwIsUnavailable() {
        for (boolean blocked : new boolean[]{true, false}) {
            AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                    "auto", "PowerVR Rogue GE8320", false, true, false, true,
                    2816, 80, true, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, LTW),
                    blocked ? Collections.singletonList(LTW) : Collections.emptyList()).decide();
            assertEquals(blocked ? MOBILE_GLUES : LTW, decision.rendererId);
            assertEquals(60, decision.resolutionPercent);
        }
    }

    @Test
    public void threeGbLimitsRespectUserChoicesAndOtherDevices() {
        for (String mode : new String[]{"custom", "quality", "auto"}) {
            boolean automatic = "auto".equals(mode);
            AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                    mode, "PowerVR Rogue GE8320", false, true, false, !automatic,
                    3072, 80, false, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, LTW),
                    Collections.emptyList()).decide();
            assertEquals(MOBILE_GLUES, decision.rendererId);
            assertEquals(80, decision.resolutionPercent);
        }
        AdaptiveGraphicsPolicy.Decision desktop = new AdaptiveGraphicsPolicy.Input(
                "auto", "PowerVR Rogue GE8320", false, true, true, true,
                3072, 45, false, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, LTW),
                Collections.emptyList()).decide();
        assertEquals(MOBILE_GLUES, desktop.rendererId);
        assertEquals(45, desktop.resolutionPercent);
    }

    @Test
    public void lowMemory32BitDesktopGlVersionKeepsCompatibilityRenderer() {
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "auto", "PowerVR Rogue GE8300", false, true, true, true,
                1794, 75, false, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, LTW),
                Collections.emptyList()).decide();

        assertEquals(MOBILE_GLUES, decision.rendererId);
    }

    @Test
    public void customModeNeverOverridesBaseline() {
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "custom", "Adreno (TM) 640", true, true, false, false, 4096, 80,
                false, KOPPER, Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER),
                Collections.emptyList()).decide();

        assertEquals(KOPPER, decision.rendererId);
        assertEquals(80, decision.resolutionPercent);
        assertFalse(decision.adapted);
    }

    @Test
    public void blockedRendererIsSkipped() {
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "auto", "Adreno (TM) 640", true, true, false, false, 8192, 100,
                false, MOBILE_GLUES, Arrays.asList(MOBILE_GLUES, FREEDRENO, KOPPER),
                Collections.singletonList(FREEDRENO)).decide();

        assertEquals(MOBILE_GLUES, decision.rendererId);
    }

    @Test
    public void legacyMinecraftKeepsCompatibilityRendererWithShaders() {
        AdaptiveGraphicsPolicy.Decision decision = new AdaptiveGraphicsPolicy.Input(
                "auto", "Adreno (TM) 640", true, false, false, false, 4096, 100,
                false, "opengles2", Arrays.asList("opengles2", MOBILE_GLUES, FREEDRENO),
                Collections.emptyList()).decide();

        assertEquals("opengles2", decision.rendererId);
        assertEquals(65, decision.resolutionPercent);
    }

    private static AdaptiveGraphicsPolicy.Decision decide(String profile, String gpu,
                                                            boolean shaders, boolean modern,
                                                            boolean desktop,
                                                            long ramMb, int resolution,
                                                            java.util.List<String> compatible) {
        return new AdaptiveGraphicsPolicy.Input(profile, gpu, shaders, modern, desktop, false, ramMb,
                resolution, false, MOBILE_GLUES, compatible,
                Collections.emptyList()).decide();
    }
}
