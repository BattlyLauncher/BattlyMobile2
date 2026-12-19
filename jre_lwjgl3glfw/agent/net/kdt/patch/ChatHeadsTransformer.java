package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Some 1.19.2 chat formatters leave Chat Heads with a sender but no name position. */
public final class ChatHeadsTransformer implements Opcodes {
    private static final String HEADS = "dzwdz/chat_heads/ChatHeads";
    private static final String DATA = "dzwdz/chat_heads/HeadData";
    private static final String MATRIX = "Lcom/mojang/math/Matrix4f;";

    private ChatHeadsTransformer() { }

    public static byte[] transform(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] guarded = {false};
        reader.accept(new ClassVisitor(ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] errors) {
                MethodVisitor method = super.visitMethod(access, name, desc, sig, errors);
                if (!name.endsWith("$chatheads$renderChatHeadBeforeName")
                        || !desc.startsWith("(Lcom/mojang/blaze3d/vertex/PoseStack;I")) return method;
                return new MethodVisitor(ASM9, method) {
                    boolean sender, empty, inserted;

                    @Override public void visitFieldInsn(int op, String owner, String field, String type) {
                        if (inserted && op == GETSTATIC && HEADS.equals(owner)
                                && "renderHeadPose".equals(field) && MATRIX.equals(type)) guarded[0] = true;
                        empty = sender && op == GETSTATIC && DATA.equals(owner) && "EMPTY".equals(field);
                        sender = op == GETSTATIC && HEADS.equals(owner) && "renderHeadData".equals(field);
                        super.visitFieldInsn(op, owner, field, type);
                    }

                    @Override public void visitJumpInsn(int op, Label target) {
                        super.visitJumpInsn(op, target);
                        if (!inserted && empty && op == IF_ACMPEQ) {
                            // Reuse the mixin's cleanup branch before it pushes the pose stack.
                            super.visitFieldInsn(GETSTATIC, HEADS, "renderHeadPose", MATRIX);
                            super.visitJumpInsn(IFNULL, target);
                            inserted = true;
                        }
                        empty = false;
                    }
                };
            }
        }, 0);
        if (!guarded[0]) return null;
        System.out.println("[Battly] Guarded Chat Heads against missing text positions");
        return writer.toByteArray();
    }
}
