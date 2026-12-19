package net.kdt.patch;

import java.io.InputStream;
import net.kdt.patch.asm.*;

public final class ChlorideJeiTransformer {
    private static final String PLUGIN = "me/srrapero720/chloride/mixins/MixinPlugin";
    private static final String TARGET = "mezz/jei/gui/overlay/IngredientListOverlay";
    private static final String MIXIN = "me.srrapero720.chloride.mixins.impl.jei_rei_emi.JeiOverlayMixin";

    private ChlorideJeiTransformer() { }

    public static byte[] transform(ClassLoader loader, byte[] original) {
        if (loader == null) return null;
        final boolean[] hasButton = {false};
        final boolean[] incompatibleShadow = {false};
        try (InputStream input = loader.getResourceAsStream(TARGET + ".class");
             InputStream mixin = loader.getResourceAsStream(MIXIN.replace('.', '/') + ".class")) {
            if (input == null || mixin == null) return null;
            new ClassReader(mixin).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    if (!"configButton".equals(name)
                            || !"Lmezz/jei/gui/elements/GuiIconToggleButton;".equals(desc)) return null;
                    return new FieldVisitor(Opcodes.ASM9) {
                        @Override public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                            if ("Lorg/spongepowered/asm/mixin/Shadow;".equals(desc)) incompatibleShadow[0] = true;
                            return null;
                        }
                    };
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            ClassReader target = new ClassReader(input);
            if (!TARGET.equals(target.getClassName())) return null;
            target.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    if ("configButton".equals(name)
                            && "Lmezz/jei/gui/elements/GuiIconToggleButton;".equals(desc)) hasButton[0] = true;
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (Exception unsupported) { return null; }
        if (hasButton[0] || !incompatibleShadow[0]) return null;
        ClassReader reader = new ClassReader(original);
        if (!PLUGIN.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, exceptions);
                if (!"shouldApplyMixin".equals(name) || !"(Ljava/lang/String;Ljava/lang/String;)Z".equals(desc)
                        || (access & Opcodes.ACC_STATIC) != 0) return method;
                changed[0] = true;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override public void visitCode() {
                        super.visitCode();
                        Label unchanged = new Label();
                        super.visitLdcInsn(MIXIN);
                        super.visitVarInsn(Opcodes.ALOAD, 2);
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false);
                        super.visitJumpInsn(Opcodes.IFEQ, unchanged);
                        super.visitInsn(Opcodes.ICONST_0);
                        super.visitInsn(Opcodes.IRETURN);
                        super.visitLabel(unchanged);
                        super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                    }
                };
            }
        }, 0);
        if (!changed[0]) return null;
        System.out.println("[Battly] Skipped Chloride's incompatible JEI overlay mixin; update Chloride for full overlay controls.");
        return writer.toByteArray();
    }
}
