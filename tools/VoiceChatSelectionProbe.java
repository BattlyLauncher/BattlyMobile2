import java.nio.file.*;
import java.util.jar.*;
import net.kdt.patch.VoiceChatMicrophoneTransformer;
import net.kdt.patch.asm.*;

public final class VoiceChatSelectionProbe {
    public static void main(String[] args) throws Exception {
        String name = "de/maxhenkel/voicechat/voice/client/microphone/MicrophoneManager";
        try (JarFile jar = new JarFile(args[0])) {
            byte[] original = jar.getInputStream(jar.getJarEntry(name + ".class")).readAllBytes();
            byte[] patched = VoiceChatMicrophoneTransformer.transform(name, original);
            if (System.getenv("POJAV_NATIVEDIR") == null) {
                if (patched != null) throw new AssertionError("Desktop backend was changed");
                System.out.println("PASS: desktop backend unchanged");
                return;
            }
            if (patched == null) throw new AssertionError("Official mod was not adapted");
            final int[] calls = {0};
            new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                    if (!n.equals("createMicrophone") && !n.equals("deviceNames")) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitMethodInsn(int op, String owner, String method, String desc, boolean itf) {
                            if (method.equals("createJavaMicrophone") || method.equals("getAllMicrophones")) calls[0]++;
                            else throw new AssertionError("Desktop selection remains: " + owner + "." + method);
                        }
                    };
                }
            }, 0);
            if (calls[0] != 2) throw new AssertionError("Both creation and device list must use JavaSound");
            ClassWriter changed = new ClassWriter(0);
            new ClassReader(original).accept(new ClassVisitor(Opcodes.ASM9, changed) {
                @Override public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                    return n.equals("createJavaMicrophone") ? null : super.visitMethod(a, n, d, s, e);
                }
            }, 0);
            if (VoiceChatMicrophoneTransformer.transform(name, changed.toByteArray()) != null)
                throw new AssertionError("Unknown API must remain untouched");
            System.out.println("PASS: official microphone selection, enumeration and unknown-API guard");
        }
    }
}
