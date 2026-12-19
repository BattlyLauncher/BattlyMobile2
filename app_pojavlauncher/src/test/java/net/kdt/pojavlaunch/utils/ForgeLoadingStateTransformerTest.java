package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.*;
import java.io.File;
import java.net.URLClassLoader;
import static org.junit.Assert.*;

public class ForgeLoadingStateTransformerTest {
    private static final String OWNER = "net/minecraftforge/client/loading/ClientModLoader";
    private static final String ERROR = "net/minecraftforge/fml/LoadingFailedException";
    private static final String[] ARGS = {"net/minecraft/client/Minecraft", "net/minecraft/server/packs/repository/PackRepository", "net/minecraft/server/packs/resources/ReloadableResourceManager"};

    @Test public void propagatesOriginalLoadingFailureAndLeavesHealthyLoadingAlone() throws Exception {
        try (URLClassLoader agent = new URLClassLoader(new java.net.URL[]{new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL()}, null)) {
            java.lang.reflect.Method transform = agent.loadClass("net.kdt.patch.ForgeLoadingStateTransformer").getMethod("transform", byte[].class);
            FixtureLoader loader = new FixtureLoader(agent);
            Class<?> errorType = loader.define(ERROR, object(ERROR, "java/lang/RuntimeException"));
            Class<?>[] parameters = new Class<?>[3];
            for (int i=0; i<3; i++) parameters[i] = loader.define(ARGS[i], object(ARGS[i], "java/lang/Object"));
            byte[] fixed = (byte[])transform.invoke(null, (Object)fixture(true)); assertNotNull(fixed);
            Class<?> type = loader.define(OWNER, fixed);
            java.lang.reflect.Method begin = type.getMethod("begin", parameters);
            begin.invoke(null, new Object[]{null,null,null});
            assertEquals(1, type.getField("calls").getInt(null));
            RuntimeException failure = (RuntimeException)errorType.getConstructor().newInstance();
            type.getField("error").set(null, failure);
            try { begin.invoke(null, new Object[]{null,null,null}); fail("Broken Forge must not continue"); }
            catch (java.lang.reflect.InvocationTargetException expected) { assertSame(failure, expected.getCause()); }
            assertSame(failure, type.getField("error").get(null));
            type.getField("error").set(null, null);
            begin.invoke(null, new Object[]{null,null,null});
            assertEquals(3, type.getField("calls").getInt(null));
            assertNull(transform.invoke(null, (Object)fixture(false)));
        }
    }

    private static byte[] object(String name, String parent) {
        ClassWriter w = new ClassWriter(0); w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, parent, null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(1,1); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static byte[] fixture(boolean errorField) {
        ClassWriter w = new ClassWriter(0); w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, OWNER, null, "java/lang/Object", null);
        if (errorField) w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "error", "L"+ERROR+";", null, null).visitEnd();
        w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "calls", "I", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "begin", "(L"+ARGS[0]+";L"+ARGS[1]+";L"+ARGS[2]+";)V", null, null);
        m.visitCode(); m.visitFieldInsn(Opcodes.GETSTATIC, OWNER, "calls", "I"); m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IADD); m.visitFieldInsn(Opcodes.PUTSTATIC, OWNER, "calls", "I");
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(2,3); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static class FixtureLoader extends ClassLoader {
        FixtureLoader(ClassLoader parent) { super(parent); }
        Class<?> define(String name, byte[] bytes) { return defineClass(name.replace('/', '.'), bytes, 0, bytes.length); }
    }
}
