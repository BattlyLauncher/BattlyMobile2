package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Publishes Minecraft's own FPS sample, independent of the presentation backend. */
public final class GameFpsTransformer {
    private static boolean announced;
    private static boolean loadAttempted;
    private GameFpsTransformer() { }

    public static byte[] transform(String name, byte[] original) {
        final String field;
        if ("net/minecraft/client/Minecraft".equals(name)) field = "fps";
        else if ("net/minecraft/class_310".equals(name)) field = "field_1738";
        else return null;
        int version = ((original[6] & 255) << 8) | (original[7] & 255);
        byte[] readable = original.clone();
        if (version > 65) { readable[6] = 0; readable[7] = 65; }
        ClassReader reader = new ClassReader(readable);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public void visit(int v, int access, String n, String signature, String parent, String[] interfaces) {
                super.visit(version, access, n, signature, parent, interfaces);
            }
            @Override public MethodVisitor visitMethod(int access, String n, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, desc, signature, exceptions)) {
                    @Override public void visitFieldInsn(int opcode, String owner, String n, String desc) {
                        if (opcode == Opcodes.PUTSTATIC && name.equals(owner) && field.equals(n) && "I".equals(desc)) {
                            super.visitInsn(Opcodes.DUP);
                            super.visitFieldInsn(opcode, owner, n, desc);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "net/kdt/patch/GameFpsTransformer",
                                    "publish", "(I)V", false);
                            changed[0] = true;
                        } else super.visitFieldInsn(opcode, owner, n, desc);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    public static void publish(int fps) {
        try {
            nativePublish(fps);
            if (fps > 0 && !announced) {
                announced = true;
                System.out.println("[Battly] Minecraft FPS telemetry active.");
            }
        }
        catch (UnsatisfiedLinkError unavailable) {
            // SDL-only Minecraft never initializes GLFW's runtime JNI library.
            // Wait for a real frame sample so game initialization has completed.
            if (fps > 0 && !loadAttempted) {
                loadAttempted = true;
                try { System.loadLibrary("pojavexec"); }
                catch (LinkageError | SecurityException ignored) {
                    // Older/native-plugin builds can continue using renderer FPS.
                }
            }
        }
    }

    private static native void nativePublish(int fps);
}
