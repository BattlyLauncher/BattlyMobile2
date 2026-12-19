package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Keep the mod's JavaSound implementation; only replace its desktop backend selection. */
public final class VoiceChatMicrophoneTransformer {
    private static final String OWNER = "de/maxhenkel/voicechat/voice/client/microphone/MicrophoneManager";
    private static final String MIC = "()Lde/maxhenkel/voicechat/voice/client/microphone/Microphone;";

    public static byte[] transform(String name, byte[] bytes) {
        if (!OWNER.equals(name) || System.getenv("POJAV_NATIVEDIR") == null) return null;
        ClassReader reader = new ClassReader(bytes);
        final int[] found = {0};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                if ((access & Opcodes.ACC_STATIC) == 0) return null;
                if (n.equals("createJavaMicrophone") && d.equals(MIC)) found[0] |= 1;
                if (n.equals("createMicrophone") && d.equals(MIC)) found[0] |= 2;
                if (n.equals("deviceNames") && d.equals("()Ljava/util/List;")) found[0] |= 4;
                return null;
            }
        }, ClassReader.SKIP_CODE);
        if (found[0] != 7) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                MethodVisitor mv = super.visitMethod(access, n, d, s, e);
                if ((n.equals("createMicrophone") && d.equals(MIC))
                        || (n.equals("deviceNames") && d.equals("()Ljava/util/List;"))) {
                    mv.visitCode();
                    if (n.equals("createMicrophone")) mv.visitMethodInsn(Opcodes.INVOKESTATIC, OWNER, "createJavaMicrophone", MIC, false);
                    else mv.visitMethodInsn(Opcodes.INVOKESTATIC,
                            "de/maxhenkel/voicechat/voice/client/microphone/JavaxMicrophone", "getAllMicrophones", d, false);
                    mv.visitInsn(Opcodes.ARETURN);
                    mv.visitMaxs(0, 0);
                    mv.visitEnd();
                    return null;
                }
                return mv;
            }
        }, 0);
        System.out.println("[BattlyAudio] Simple Voice Chat uses Android JavaSound capture");
        return writer.toByteArray();
    }
}
