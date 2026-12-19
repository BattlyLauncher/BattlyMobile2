package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.jar.JarFile;

import static org.junit.Assert.*;

public class GraphicsCrashTransformerTest {
    @Test public void normalizesOnlyTheEndOfDaysForgeHudColorArgument() throws Exception {
        String hud = "com/endofdays/client/render/gui/EndDayTimeDayHudRender";
        String signature = "(Lnet/minecraftforge/client/gui/overlay/ForgeGui;Lnet/minecraft/client/gui/GuiGraphics;FII)V";
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, hud, null, "java/lang/Object", null);
        for (String name : new String[]{"render", "other"}) {
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_STATIC, name, signature, null, null);
            method.visitCode();
            method.visitLdcInsn("0xFFFFFF");
            method.visitMethodInsn(Opcodes.INVOKESTATIC, "net/minecraft/network/chat/TextColor", "m_131268_",
                    "(Ljava/lang/String;)Lnet/minecraft/network/chat/TextColor;", false);
            method.visitInsn(Opcodes.POP);
            method.visitInsn(Opcodes.RETURN);
            method.visitMaxs(1, 5);
            method.visitEnd();
        }
        try (URLClassLoader agent = openAgent()) {
            Method transform = agent.loadClass("net.kdt.patch.GraphicsCrashTransformer")
                    .getDeclaredMethod("fixDayHudColor", byte[].class);
            transform.setAccessible(true);
            byte[] patched = (byte[]) transform.invoke(null, writer.toByteArray());
            assertNotNull(patched);
            assertEquals(1, calls(patched, "render", "java/lang/String", "replace"));
            assertEquals(0, calls(patched, "other", "java/lang/String", "replace"));
        }
    }

    @Test public void onlyPatchesTheFabricAtlasAllocationOnceAndNeverAnimationTicks() throws Exception {
        String atlas = "net/minecraft/class_1059";
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, atlas, null, "java/lang/Object", null);
        for (String name : new String[]{"method_45848", "tick"}) {
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, name,
                    "(Lnet/minecraft/class_7766$class_7767;)V", null, null);
            method.visitCode();
            for (int i = 0; i < 4; i++) method.visitInsn(Opcodes.ICONST_1);
            method.visitMethodInsn(Opcodes.INVOKESTATIC, "com/mojang/blaze3d/platform/TextureUtil",
                    "prepareImage", "(IIII)V", false);
            method.visitInsn(Opcodes.RETURN);
            method.visitMaxs(4, 2);
            method.visitEnd();
        }
        try (URLClassLoader agent = openAgent()) {
            Method transform = agent.loadClass("net.kdt.patch.AtlasUploadTransformer")
                    .getDeclaredMethod("transform", byte[].class);
            transform.setAccessible(true);
            byte[] patched = (byte[]) transform.invoke(null, writer.toByteArray());
            assertNotNull(patched);
            assertEquals(1, calls(patched, "method_45848", atlas, "battly$allocateAtlas"));
            assertEquals(0, calls(patched, "tick", atlas, "battly$allocateAtlas"));
            assertEquals(1, calls(patched, "battly$allocateAtlas", "org/lwjgl/opengl/GL11", "glReadPixels"));
            assertNull(transform.invoke(null, patched));
        }
    }

    private static final String VULKAN = "net/vulkanmod/vulkan/Renderer";
    private static final String SODIUM = "net/caffeinemc/mods/sodium/client/gpu/arena/staging/MojangStagingBuffer";

    @Test
    public void vulkanUsesTheAllocatedListOnlyInCleanup() throws Exception {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, VULKAN, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PRIVATE, "renderFinishedSemaphores", "Ljava/util/ArrayList;", null, null).visitEnd();
        for (String name : new String[]{"destroySyncObjects", "createSyncObjects"}) {
            MethodVisitor method = writer.visitMethod(Opcodes.ACC_PRIVATE, name, "()V", null, null);
            method.visitCode();
            method.visitInsn(Opcodes.ACONST_NULL);
            method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "net/vulkanmod/vulkan/framebuffer/SwapChain",
                    "getImagesNum", "()I", false);
            method.visitInsn(Opcodes.POP);
            method.visitInsn(Opcodes.RETURN);
            method.visitMaxs(1, 1);
            method.visitEnd();
        }
        byte[] patched = transform(VULKAN, writer.toByteArray(), false);
        assertNotNull(patched);
        assertEquals(1, calls(patched, "destroySyncObjects", "java/util/ArrayList", "size"));
        assertEquals(0, calls(patched, "destroySyncObjects", null, "getImagesNum"));
        assertEquals(1, calls(patched, "createSyncObjects", null, "getImagesNum"));
    }

    @Test
    public void sodiumUsesFallbackOnlyWhenRequestedAndKeepsJava25ClassVersion() throws Exception {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(69, Opcodes.ACC_PUBLIC, SODIUM, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        method.visitInsn(Opcodes.ACONST_NULL);
        method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "com/mojang/blaze3d/systems/DeviceFeatures",
                "persistentMapping", "()Z", false);
        method.visitInsn(Opcodes.POP);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(1, 2);
        method.visitEnd();
        byte[] original = writer.toByteArray();
        assertNull(transform(SODIUM, original, false));
        byte[] patched = transform(SODIUM, original, true);
        assertNotNull(patched);
        assertEquals(69, patched[7] & 255);
        // The test runner's bundled ASM predates Java 25.
        patched[7] = 65;
        assertEquals(0, calls(patched, "<init>", null, "persistentMapping"));
    }

    @Test
    public void sdlReadinessIsInjectedIntoThePackagedLwjglBinding() throws Exception {
        for (String version : new String[]{"3.4.1", "3.4.2", "3.4.3"}) {
            File source = new File("src/main/assets/components/lwjgl3/" + version + "/lwjgl-sdl.jar");
            try (JarFile jar = new JarFile(source);
                 InputStream stream = jar.getInputStream(jar.getJarEntry("org/lwjgl/sdl/SDLInit.class"));
                 URLClassLoader agent = openAgent()) {
                Method transform = agent.loadClass("net.kdt.patch.GraphicsCrashTransformer")
                        .getDeclaredMethod("prepareSdlBeforeInit", byte[].class);
                transform.setAccessible(true);
                byte[] original = stream.readAllBytes();
                byte[] patched = (byte[]) transform.invoke(null, original);
                assertNotNull(patched);
                assertEquals(0, calls(original, "SDL_Init", "org/lwjgl/sdl/SDLMain", "SDL_SetMainReady"));
                assertEquals(1, calls(patched, "SDL_Init", "org/lwjgl/sdl/SDLMain", "SDL_SetMainReady"));
            }
        }
    }

    @Test
    public void spirvKeepsValidationRequiredAndChecksMissingOptionalPointers() throws Exception {
        verifySpirv("3.4.2");
        verifySpirv("3.4.3");
    }

    private void verifySpirv(String version) throws Exception {
        String spv = "org/lwjgl/util/shaderc/SPV";
        File source = new File("src/main/assets/components/lwjgl3/" + version + "/lwjgl-shaderc.jar");
        try (JarFile jar = new JarFile(source); URLClassLoader agent = openAgent()) {
            Method transform = agent.loadClass("net.kdt.patch.GraphicsCrashTransformer")
                    .getDeclaredMethod("allowMissingSpirvTooling", String.class, byte[].class);
            transform.setAccessible(true);
            byte[] functions, api;
            try (InputStream input = jar.getInputStream(jar.getJarEntry(spv + "$Functions.class"))) {
                functions = input.readAllBytes();
            }
            try (InputStream input = jar.getInputStream(jar.getJarEntry(spv + ".class"))) {
                api = input.readAllBytes();
            }
            byte[] patchedFunctions = (byte[]) transform.invoke(null, spv + "$Functions", functions);
            byte[] patchedApi = (byte[]) transform.invoke(null, spv, api);
            assertNotNull(patchedFunctions);
            assertNotNull(patchedApi);
            assertEquals(15, calls(patchedFunctions, "<clinit>", "org/lwjgl/system/APIUtil",
                    "apiGetFunctionAddressOptional"));
            int originallyRequired = calls(functions, "<clinit>", "org/lwjgl/system/APIUtil", "apiGetFunctionAddress");
            assertTrue(originallyRequired > 15);
            assertEquals(originallyRequired - 15, calls(patchedFunctions, "<clinit>", "org/lwjgl/system/APIUtil",
                    "apiGetFunctionAddress"));
            assertEquals(1, calls(patchedApi, "nspvSoftwareVersionString", "org/lwjgl/system/Checks", "check"));
            assertEquals(1, calls(patchedApi, "spvReducerOptionsCreate", "org/lwjgl/system/Checks", "check"));
            assertEquals(calls(api, "spvContextCreate", "org/lwjgl/system/Checks", "check"),
                    calls(patchedApi, "spvContextCreate", "org/lwjgl/system/Checks", "check"));
        }
    }

    private static byte[] transform(String owner, byte[] input, boolean enabled) throws Exception {
        try (URLClassLoader agent = openAgent()) {
            return (byte[]) agent.loadClass("net.kdt.patch.GraphicsCrashTransformer")
                    .getMethod("transform", String.class, byte[].class, boolean.class)
                    .invoke(null, owner, input, enabled);
        }
    }

    private static URLClassLoader openAgent() throws Exception {
        URL jar = new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL();
        return new URLClassLoader(new URL[]{jar}, null);
    }

    private static int calls(byte[] code, String target, String expectedOwner, String expectedName) {
        int[] count = {0};
        new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                if (!target.equals(name)) return null;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if ((expectedOwner == null || expectedOwner.equals(owner)) && expectedName.equals(name)) count[0]++;
                    }
                };
            }
        }, 0);
        return count[0];
    }
}
