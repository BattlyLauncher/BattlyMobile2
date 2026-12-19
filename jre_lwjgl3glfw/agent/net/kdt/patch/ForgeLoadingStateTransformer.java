package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Stop before rendering when Forge aborted resource registration. */
public final class ForgeLoadingStateTransformer {
    private static final String OWNER = "net/minecraftforge/client/loading/ClientModLoader";
    private static final String ERROR = "Lnet/minecraftforge/fml/LoadingFailedException;";
    private static final String BEGIN = "(Lnet/minecraft/client/Minecraft;Lnet/minecraft/server/packs/repository/PackRepository;Lnet/minecraft/server/packs/resources/ReloadableResourceManager;)V";
    private ForgeLoadingStateTransformer() { }

    public static byte[] transform(byte[] original) {
        ClassReader reader = new ClassReader(original);
        if (!OWNER.equals(reader.getClassName())) return null;
        final boolean[] hasError = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                if ("error".equals(name) && ERROR.equals(desc) && (access & Opcodes.ACC_STATIC) != 0) hasError[0] = true;
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (!hasError[0]) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor delegate = super.visitMethod(access, name, desc, signature, exceptions);
                if (!"begin".equals(name) || !BEGIN.equals(desc) || (access & Opcodes.ACC_STATIC) == 0) return delegate;
                return new MethodVisitor(Opcodes.ASM9, delegate) {
                    @Override public void visitInsn(int opcode) {
                        if (opcode == Opcodes.RETURN) {
                            changed[0] = true;
                            // Avoid a new branch/frame at a method exit with loader-specific locals.
                            super.visitFieldInsn(Opcodes.GETSTATIC, OWNER, "error", ERROR);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "net/kdt/patch/ForgeLoadingStateTransformer",
                                    "throwIfFailed", "(Ljava/lang/RuntimeException;)V", false);
                        }
                        super.visitInsn(opcode);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    public static void throwIfFailed(RuntimeException error) {
        if (error != null) throw error;
    }
}
