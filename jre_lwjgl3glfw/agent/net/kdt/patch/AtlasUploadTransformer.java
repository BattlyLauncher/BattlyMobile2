package net.kdt.patch;

import net.kdt.patch.asm.ClassReader;
import net.kdt.patch.asm.ClassVisitor;
import net.kdt.patch.asm.ClassWriter;
import net.kdt.patch.asm.MethodVisitor;
import net.kdt.patch.asm.Opcodes;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

final class AtlasUploadTransformer {
    static final String ATLAS = "net/minecraft/class_1059";
    private static final String HELPER = "battly$allocateAtlas";

    private AtlasUploadTransformer() {}

    static byte[] transform(byte[] original) throws IOException {
        ClassReader reader = new ClassReader(original);
        if (!ATLAS.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] injected = {false};
        boolean[] duplicate = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] errors) {
                if (HELPER.equals(name)) duplicate[0] = true;
                MethodVisitor method = super.visitMethod(access, name, desc, signature, errors);
                if (!"method_45848".equals(name) || !"(Lnet/minecraft/class_7766$class_7767;)V".equals(desc)) {
                    return method;
                }
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                        if (opcode == Opcodes.INVOKESTATIC && "com/mojang/blaze3d/platform/TextureUtil".equals(owner)
                                && "prepareImage".equals(name) && "(IIII)V".equals(desc) && !injected[0]) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, ATLAS, HELPER, "()V", false);
                            injected[0] = true;
                        }
                    }
                };
            }
        }, 0);
        if (!injected[0] || duplicate[0]) return null;

        // Copy the helper into Minecraft so it uses Fabric's own LWJGL classes and GL context.
        try (InputStream stream = AtlasUploadTransformer.class.getResourceAsStream("AtlasUploadTransformer.class")) {
            if (stream == null) return null;
            new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] errors) {
                    if (!HELPER.equals(name)) return null;
                    return writer.visitMethod(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                            name, desc, null, null);
                }
            }, ClassReader.SKIP_DEBUG);
        }
        return writer.toByteArray();
    }

    // ANGLE otherwise defers storage and accumulates tens of thousands of pending subimage
    // updates. Read one pixel before uploading sprites, without touching the draw framebuffer.
    private static void battly$allocateAtlas() {
        int tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (tex == 0 || GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH) < 4096
                || GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT) < 2048) return;
        if (GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) != 0
                || GL11.glGetInteger(GL11.GL_PACK_SKIP_ROWS) != 0
                || GL11.glGetInteger(GL11.GL_PACK_SKIP_PIXELS) != 0) return;
        int previous = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int fbo = GL30.glGenFramebuffers();
        if (fbo == 0) return;
        try {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_READ_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE) {
                GL11.glReadPixels(0, 0, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, ByteBuffer.allocateDirect(8));
                System.out.println("[Battly] Preallocated large texture atlas");
            }
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous);
            GL30.glDeleteFramebuffers(fbo);
        }
    }
}
