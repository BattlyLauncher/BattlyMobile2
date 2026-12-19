package net.kdt.patch;

import net.kdt.patch.asm.*;

/** A missing optional mod resource pack must not crash the video-options screen. */
public final class ForgeResourcePackTransformer {
    private static final String OWNER = "net/minecraftforge/resource/ResourcePackLoader";
    private static final String INFO = "net/minecraftforge/forgespi/language/IModFileInfo";
    private static final String FILE = "net/minecraftforge/forgespi/locating/IModFile";
    private static final String PACK = "net/minecraftforge/resource/PathPackResources";
    private static final String LOOKUP = "(L" + FILE + ";)L" + PACK + ";";
    private static final String FACTORY = "(L" + INFO + ";)L" + PACK + ";";
    private ForgeResourcePackTransformer() { }

    public static byte[] transform(byte[] original) {
        ClassReader reader = new ClassReader(original);
        if (!OWNER.equals(reader.getClassName())) return null;
        final boolean[] hasMap = {false};
        final boolean[] hasFactory = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                if ("modResourcePacks".equals(name) && "Ljava/util/Map;".equals(desc)
                        && (access & Opcodes.ACC_STATIC) != 0) hasMap[0] = true;
                return null;
            }
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                if ("createPackForMod".equals(name) && FACTORY.equals(desc)
                        && (access & Opcodes.ACC_STATIC) != 0) hasFactory[0] = true;
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (!hasMap[0] || !hasFactory[0]) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor delegate = super.visitMethod(access, name, desc, signature, exceptions);
                if (!name.startsWith("lambda$getPackFor$") || !LOOKUP.equals(desc)
                        || (access & Opcodes.ACC_STATIC) == 0) return delegate;
                changed[0] = true;
                return new MethodVisitor(Opcodes.ASM9, delegate) {
                    @Override public void visitCode() {
                        super.visitCode();
                        Label initialized = new Label();
                        super.visitFieldInsn(Opcodes.GETSTATIC, OWNER, "modResourcePacks", "Ljava/util/Map;");
                        super.visitJumpInsn(Opcodes.IFNONNULL, initialized);
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKEINTERFACE, FILE, "getModFileInfo", "()L" + INFO + ";", true);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, OWNER, "createPackForMod", FACTORY, false);
                        super.visitInsn(Opcodes.ARETURN);
                        super.visitLabel(initialized);
                        super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }
}
