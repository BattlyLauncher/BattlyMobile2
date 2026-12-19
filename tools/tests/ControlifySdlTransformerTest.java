import java.util.jar.JarFile;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import net.kdt.patch.ControlifySdlTransformer;
import net.kdt.patch.asm.*;

public final class ControlifySdlTransformerTest {
    public static void main(String[] args) throws Exception {
        byte[] original;
        try (JarFile jar = new JarFile(args[0]); InputStream in = jar.getInputStream(jar.getJarEntry(
                "dev/isxander/controlify/controllermanager/SDLControllerManager.class"))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] block = new byte[8192];
            int count;
            while ((count = in.read(block)) != -1) out.write(block, 0, count);
            original = out.toByteArray();
        }
        byte[] patched = ControlifySdlTransformer.transform(original);
        if (patched == null) throw new AssertionError("Real Controlify was not transformed");
        final int[] calls = new int[3];
        if (patched[7] != original[7]) throw new AssertionError("Class version changed");
        byte[] readable = patched.clone();
        readable[6] = 0;
        readable[7] = 65;
        new ClassReader(readable).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                        if (!"dev/isxander/sdl/SdlEvents".equals(owner)) return;
                        if ("SDL_SetEventFilter".equals(method)) calls[0]++;
                        if ("SDL_PollEvent".equals(method)) calls[1]++;
                        if ("SDL_PeepEvents".equals(method)) calls[2]++;
                    }
                };
            }
        }, 0);
        if (calls[0] != 0 || calls[1] != 0 || calls[2] != 1) throw new AssertionError("Unsafe SDL queue access remains");
        if (ControlifySdlTransformer.transform(patched) != null) throw new AssertionError("Patch is not idempotent");
        System.out.println("Controlify real-jar shared-queue regression passed");
    }
}
