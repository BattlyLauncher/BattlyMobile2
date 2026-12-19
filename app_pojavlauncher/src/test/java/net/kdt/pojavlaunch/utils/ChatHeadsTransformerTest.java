package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.*;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.objectweb.asm.Opcodes.*;

public class ChatHeadsTransformerTest {
    @Test public void missingPoseTakesExistingCleanupBranch() throws Exception {
        URL agent = new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL();
        try (URLClassLoader loader = new URLClassLoader(new URL[]{agent}, null)) {
            java.lang.reflect.Method patch = loader.loadClass("net.kdt.patch.ChatHeadsTransformer")
                    .getMethod("transform", byte[].class);
            assertNull(patch.invoke(null, fixture("Lorg/joml/Matrix4f;")));
            byte[] patched = (byte[]) patch.invoke(null, fixture("Lcom/mojang/math/Matrix4f;"));
            assertNotNull(patched);
            List<Label> targets = new ArrayList<>();
            new ClassReader(patched).accept(new ClassVisitor(ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] errors) {
                    return new MethodVisitor(ASM9) {
                        @Override public void visitJumpInsn(int op, Label target) {
                            assertEquals(targets.isEmpty() ? IF_ACMPEQ : IFNULL, op);
                            targets.add(target);
                        }
                    };
                }
            }, 0);
            assertEquals(2, targets.size());
            assertSame(targets.get(0), targets.get(1));
        }
    }

    private static byte[] fixture(String matrix) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(V17, ACC_PUBLIC, "net/minecraft/client/gui/components/ChatComponent", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, "handler$x$chatheads$renderChatHeadBeforeName",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;I)V", null, null);
        String owner = "dzwdz/chat_heads/ChatHeads";
        String data = "dzwdz/chat_heads/HeadData";
        Label cleanup = new Label();
        method.visitCode();
        method.visitFieldInsn(GETSTATIC, owner, "renderHeadData", "L" + data + ";");
        method.visitFieldInsn(GETSTATIC, data, "EMPTY", "L" + data + ";");
        method.visitJumpInsn(IF_ACMPEQ, cleanup);
        method.visitFieldInsn(GETSTATIC, owner, "renderHeadPose", matrix);
        method.visitInsn(POP);
        method.visitLabel(cleanup);
        method.visitInsn(RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
