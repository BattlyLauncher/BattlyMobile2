package net.kdt.patch;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import net.kdt.patch.asm.ClassReader;
import net.kdt.patch.asm.ClassVisitor;
import net.kdt.patch.asm.ClassWriter;
import net.kdt.patch.asm.FieldVisitor;
import net.kdt.patch.asm.Label;
import net.kdt.patch.asm.MethodVisitor;
import net.kdt.patch.asm.Opcodes;

/** Load the packaged Android binding from the mod's own class loader, not the agent's. */
public final class PhysXNativeTransformer implements Opcodes {
    private static final String LOADER = "de/fabmax/physxjni/Loader";
    private static final String ATOMIC = "java/util/concurrent/atomic/AtomicBoolean";
    private static final String FLAGS = "physx/physics/PxSceneFlagEnum";

    private PhysXNativeTransformer() { }

    public static byte[] transform(String name, byte[] original) throws Exception {
        String path = System.getProperty("battly.physx.path");
        String version = System.getProperty("battly.physx.binding");
        if (path == null || version == null) return null;
        String arch = System.getProperty("os.arch", "");
        if (!"aarch64".equals(arch) && !"arm64".equals(arch)) return null;
        boolean threadManager = "0.4.15".equals(version) || "1.0.0".equals(version) || "1.1.0".equals(version);
        boolean bridgeFlags = "2.2.2".equals(version);
        if (!threadManager && !bridgeFlags && !"2.3.2".equals(version) && !"2.5.1".equals(version)) return null;
        File so = new File(path);
        String nativeVersion = bridgeFlags ? "2.3.2" : version;
        if ("1.0.0".equals(version)) nativeVersion = "1.1.0";
        String expected = "libbattly_physx_" + nativeVersion.replace('.', '_') + ".so";
        if (!so.isAbsolute() || !expected.equals(so.getName()) || !so.isFile()
                || !ImGuiNativeTransformer.matchesArchitecture(so, arch)) return null;
        ClassReader reader = new ClassReader(original);
        if (!name.equals(reader.getClassName())) return null;
        if (FLAGS.equals(name)) {
            // 2.2.2's enum initializer calls two GPU readback APIs removed by PhysX.
            if (!bridgeFlags) return null;
            try (InputStream source = PhysXNativeTransformer.class.getResourceAsStream("PxSceneFlagEnum.bin")) {
                if (source == null) return null;
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int n;
                while ((n = source.read(chunk)) != -1) buffer.write(chunk, 0, n);
                return buffer.toByteArray();
            }
        }
        if (!LOADER.equals(name)) return null;
        File scene = "2.5.1".equals(version) ? new File(so.getParentFile(), "libbattly_physx_scene_2_5_1.so") : null;
        if (scene != null && (!scene.isFile() || !ImGuiNativeTransformer.matchesArchitecture(scene, arch))) return null;
        ClassWriter writer = new ClassWriter(reader, 0);
        final boolean[] patched = {false};
        reader.accept(new ClassVisitor(ASM9, writer) {
            boolean matchingVersion, atomic;

            @Override public FieldVisitor visitField(int access, String field, String desc, String sig, Object value) {
                if ("version".equals(field)) matchingVersion = version.equals(value);
                if ("isLoaded".equals(field)) atomic = ("L" + ATOMIC + ";").equals(desc) && (access & ACC_STATIC) != 0;
                return super.visitField(access, field, desc, sig, value);
            }

            @Override public MethodVisitor visitMethod(int access, String method, String desc, String sig, String[] errors) {
                if (!matchingVersion || !atomic || !"load".equals(method) || !"()V".equals(desc)
                        || (access & ACC_STATIC) == 0) return super.visitMethod(access, method, desc, sig, errors);
                MethodVisitor mv = super.visitMethod(access | ACC_SYNCHRONIZED, method, desc, sig, errors);
                mv.visitCode();
                Label done = new Label();
                mv.visitFieldInsn(GETSTATIC, LOADER, "isLoaded", "L" + ATOMIC + ";");
                mv.visitMethodInsn(INVOKEVIRTUAL, ATOMIC, "get", "()Z", false);
                mv.visitJumpInsn(IFNE, done);
                loadLibrary(mv, path);
                if (scene != null) loadLibrary(mv, scene.getAbsolutePath());
                if (!threadManager) {
                    mv.visitIntInsn(BIPUSH, 8); // PLATFORM_ANDROID
                    mv.visitMethodInsn(INVOKESTATIC, "physx/PlatformChecks", "setPlatformBit", "(I)V", false);
                }
                mv.visitFieldInsn(GETSTATIC, LOADER, "isLoaded", "L" + ATOMIC + ";");
                mv.visitInsn(ICONST_1);
                mv.visitMethodInsn(INVOKEVIRTUAL, ATOMIC, "set", "(Z)V", false);
                if (threadManager) {
                    // JniThreadManager's static initializer calls Loader.load() again.
                    mv.visitMethodInsn(INVOKESTATIC, "physx/JniThreadManager", "init", "()Z", false);
                    mv.visitInsn(POP);
                }
                mv.visitFieldInsn(GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
                mv.visitLdcInsn("[BattlyNative] Loaded Android PhysX: " + expected + " for JNI " + version);
                mv.visitMethodInsn(INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/String;)V", false);
                mv.visitLabel(done);
                mv.visitFrame(F_SAME, 0, null, 0, null);
                mv.visitInsn(RETURN);
                mv.visitMaxs(2, 0);
                mv.visitEnd();
                patched[0] = true;
                return null;
            }
        }, 0);
        return patched[0] ? writer.toByteArray() : null;
    }

    private static void loadLibrary(MethodVisitor method, String path) {
        method.visitLdcInsn(path);
        method.visitMethodInsn(INVOKESTATIC, "java/lang/System", "load", "(Ljava/lang/String;)V", false);
    }
}
