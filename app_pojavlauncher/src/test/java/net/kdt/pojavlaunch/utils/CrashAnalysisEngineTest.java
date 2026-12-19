package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class CrashAnalysisEngineTest {
    @Test public void crashAssistantCacheWarningDoesNotMaskRealStorageFailures() {
        String helper = "[crashassistantapp process logger/error]: error changing dalvik-cache ownership : permission denied";
        assertFalse(CrashAnalysisEngine.hasStorageFailure(helper));
        assertTrue(CrashAnalysisEngine.hasStorageFailure(helper + "\noptions.txt: permission denied"));
        assertTrue(CrashAnalysisEngine.hasStorageFailure("java.nio.file.accessdeniedexception\n" + helper));
        assertTrue(CrashAnalysisEngine.hasStorageFailure("read-only file system"));
    }

    @Test public void fatalAgentFailureDoesNotBlameGraphicsOrRam() {
        String missing = "java.lang.classnotfoundexception: net.kdt.patch.lwjglpatchagent";
        assertNull(CrashAnalysisEngine.findAgentFailure(missing));
        assertEquals("lwjgl_agent", CrashAnalysisEngine.findAgentFailure(missing
                + "\nfatal error in native method: processing of -javaagent failed, processjavastart failed").code);
        assertNull(CrashAnalysisEngine.findAgentFailure("unrelated processing of -javaagent failed"));
    }

    @Test public void desktopModLibraryDoesNotOfferToResetTheRenderer() {
        assertEquals(CrashAnalysisEngine.Action.OPEN_LOG, CrashAnalysisEngine.findNativeFailure(
                "libimgui-moulberry92-java64.so is for em_x86_64 (62) instead of em_aarch64 (183)").action);
        assertNull(CrashAnalysisEngine.findNativeFailure("using em_aarch64 (183)"));
    }

    @Test public void exhaustedHeapNeverOffersToLowerTheLimit() {
        CrashAnalysisEngine.Finding heap = CrashAnalysisEngine.findMemoryFailure(
                "java.lang.outofmemoryerror: java heap space");
        assertEquals("java_heap", heap.code);
        assertFalse(CrashAnalysisEngine.canApplyRecovery(heap));
        assertEquals(CrashAnalysisEngine.Action.OPEN_LOG, CrashAnalysisEngine.findMemoryFailure(
                "outofmemoryerror: unable to create native thread").action);
        assertEquals(CrashAnalysisEngine.Action.LOWER_MEMORY, CrashAnalysisEngine.findMemoryFailure(
                "could not reserve enough space for object heap").action);
        assertNull(CrashAnalysisEngine.findMemoryFailure("jvm heap policy: initial=128mb, maximum=576mb"));
    }

    @Test public void fatalNativeAllocationIsNotAJavaHeapOrAuthenticationFailure() {
        String launch = "jvm heap policy: initial=128mb, maximum=512mb\n"
                + "failed to fetch user properties: status: 401\n"
                + "reloading resourcemanager: vanilla\n";
        assertNull(CrashAnalysisEngine.findMemoryFailure(launch));
        CrashAnalysisEngine.Finding failure = CrashAnalysisEngine.findMemoryFailure(launch
                + "libc++abi: terminating due to uncaught exception of type std::bad_alloc: std::bad_alloc");
        assertEquals("native_memory", failure.code);
        assertFalse(CrashAnalysisEngine.canApplyRecovery(failure));
        assertNull(CrashAnalysisEngine.findMemoryFailure("loading resource assets/bad_alloc.png"));
    }

    @Test public void ordinaryGlslLoggingDoesNotBlameShaderPacks() {
        assertNull(CrashAnalysisEngine.findShaderFailure(
                "Added custom env: MESA_GLSL_CACHE_DIR=/cache\n[MobileGlues] maxGlslCacheSize = 128"));
    }

    @Test public void missingNativeSpirvFunctionDoesNotSuggestDisablingShaderPacks() {
        assertEquals(CrashAnalysisEngine.Action.OPEN_LOG, CrashAnalysisEngine.findShaderFailure(
                "glsl version 330\nCaused by: java.lang.NullPointerException: A required function is missing: spvSoftwareVersionString").action);
    }

    @Test public void distinguishesVanillaCompilerErrorsFromShaderPackErrors() {
        assertEquals(CrashAnalysisEngine.Action.OPEN_LOG,
                CrashAnalysisEngine.findShaderFailure("Failed to compile vertex shader minecraft:core/test").action);
        assertEquals(CrashAnalysisEngine.Action.DISABLE_SHADERS,
                CrashAnalysisEngine.findShaderFailure("Failed to compile shader pack Example.zip").action);
    }

    @Test public void successfulNativeLoadingDoesNotSuggestResettingRenderer() {
        assertFalse(CrashAnalysisEngine.hasNativeGraphicsFailure(
                "dlopen libmobileglues.so success\nAdded custom env: LD_LIBRARY_PATH=/natives/liblwjgl\n"
                + "java.lang.UnsupportedClassVersionError: CreamyKeys class file version 65.0"));
    }

    @Test public void detectsActualGraphicsLibraryLoadErrors() {
        assertTrue(CrashAnalysisEngine.hasNativeGraphicsFailure(
                "java.lang.UnsatisfiedLinkError: /natives/libglfw.so: dlopen failed: bad ELF magic"));
        assertTrue(CrashAnalysisEngine.hasNativeGraphicsFailure(
                "[LWJGL] Failed to locate library: liblwjgl.so"));
    }

    @Test public void unrelatedNativeLibraryErrorsDoNotResetGraphics() {
        assertFalse(CrashAnalysisEngine.hasNativeGraphicsFailure(
                "java.lang.UnsatisfiedLinkError: libsqlitejdbc.so: wrong ELF class\nlibglfw.so loaded"));
    }

    @Test public void reportsTheModsRequiredJavaInsteadOfRecommendingTheSameRuntime() {
        assertEquals(21, CrashAnalysisEngine.requiredJavaVersion(
                "Caused by: java.lang.UnsupportedClassVersionError: me/anchorhelper/creamykeys/CreamyKeys "
                + "has been compiled by a more recent version of the Java Runtime (class file version 65.0), "
                + "this version of the Java Runtime only recognizes class file versions up to 61.0"));
        assertEquals(0, CrashAnalysisEngine.requiredJavaVersion("LWJGL version 3.3.3"));
    }
}
