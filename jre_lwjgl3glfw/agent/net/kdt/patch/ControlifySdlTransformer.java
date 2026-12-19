package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Controlify shares the host SDL queue on Android instead of a desktop-only copy. */
public final class ControlifySdlTransformer {
    private static final String EVENTS = "dev/isxander/sdl/SdlEvents";
    private static final String EVENT = "dev/isxander/sdl/SdlEvent";

    private ControlifySdlTransformer() { }

    public static byte[] transform(byte[] original) {
        final int version = ((original[6] & 255) << 8) | (original[7] & 255);
        byte[] readable = original.clone();
        if (version > 65) { readable[6] = 0; readable[7] = 65; }
        ClassReader reader = new ClassReader(readable);
        if (!"dev/isxander/controlify/controllermanager/SDLControllerManager".equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final int[] changes = {0, 0};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public void visit(int v, int access, String name, String signature, String parent, String[] interfaces) {
                super.visit(version, access, name, signature, parent, interfaces);
            }
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                        if (opcode == Opcodes.INVOKEINTERFACE && EVENTS.equals(owner)) {
                            if ("SDL_SetEventFilter".equals(method)
                                    && "(Ldev/isxander/sdl/SdlCallbacks$EventFilter;Ldev/isxander/sdl/SdlPointer;)V".equals(descriptor)) {
                                // A global joystick-only filter would discard Minecraft's input.
                                super.visitInsn(Opcodes.POP);
                                super.visitInsn(Opcodes.POP);
                                super.visitInsn(Opcodes.POP);
                                changes[0]++;
                                return;
                            }
                            if ("SDL_PollEvent".equals(method) && "(Ldev/isxander/sdl/SdlEvent;)Z".equals(descriptor)) {
                                super.visitInsn(Opcodes.ICONST_1);
                                super.visitTypeInsn(Opcodes.ANEWARRAY, EVENT);
                                super.visitInsn(Opcodes.DUP_X1);
                                super.visitInsn(Opcodes.SWAP);
                                super.visitInsn(Opcodes.ICONST_0);
                                super.visitInsn(Opcodes.SWAP);
                                super.visitInsn(Opcodes.AASTORE);
                                super.visitInsn(Opcodes.ICONST_2); // SDL_GETEVENT
                                super.visitIntInsn(Opcodes.SIPUSH, 1541); // JOYSTICK_ADDED
                                super.visitIntInsn(Opcodes.SIPUSH, 1542); // JOYSTICK_REMOVED
                                super.visitMethodInsn(Opcodes.INVOKEINTERFACE, EVENTS, "SDL_PeepEvents",
                                        "([Ldev/isxander/sdl/SdlEvent;III)I", true);
                                super.visitInsn(Opcodes.ICONST_0);
                                super.visitMethodInsn(Opcodes.INVOKESTATIC, "java/lang/Math", "max", "(II)I", false);
                                changes[1]++;
                                return;
                            }
                        }
                        super.visitMethodInsn(opcode, owner, method, descriptor, itf);
                    }
                };
            }
        }, 0);
        if (changes[0] == 0 || changes[1] == 0) return null;
        System.out.println("[Battly] Controlify uses joystick-only polling on the shared SDL queue.");
        return writer.toByteArray();
    }
}
