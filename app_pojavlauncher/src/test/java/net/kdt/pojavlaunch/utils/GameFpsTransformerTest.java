package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.*;
import java.io.File;
import java.net.URLClassLoader;
import static org.junit.Assert.*;

public class GameFpsTransformerTest {
    @Test public void supportsNamedAndFabricWithoutChangingTheSample() throws Exception {
        for (String owner : new String[]{"net/minecraft/client/Minecraft", "net/minecraft/class_310"}) {
            String field = owner.endsWith("class_310") ? "field_1738" : "fps";
            try (URLClassLoader agent = agent()) {
                byte[] bytes = transform(agent, owner, fixture(owner, field, Opcodes.V21));
                assertNotNull(bytes);
                Class<?> type = new ClassLoader(agent) {
                    Class<?> define() { return defineClass(owner.replace('/', '.'), bytes, 0, bytes.length); }
                }.define();
                type.getMethod("sample", int.class).invoke(null, 137);
                assertEquals(137, type.getField(field).getInt(null));
                type.getMethod("sample", int.class).invoke(null, 0);
                assertEquals(0, type.getField(field).getInt(null));
            }
        }
    }

    @Test public void supportsJava25AndIgnoresUnknownLayouts() throws Exception {
        try (URLClassLoader agent = agent()) {
            String name = "net/minecraft/client/Minecraft";
            byte[] patched = transform(agent, name, fixture(name, "fps", 69));
            assertNotNull(patched);
            assertEquals(69, patched[7] & 255);
            assertNull(transform(agent, name, fixture(name, "unrelated", Opcodes.V21)));
            assertNull(transform(agent, "unrelated/Class", fixture(name, "fps", Opcodes.V21)));
        }
    }

    private static byte[] transform(ClassLoader agent, String name, byte[] input) throws Exception {
        return (byte[])agent.loadClass("net.kdt.patch.GameFpsTransformer")
                .getMethod("transform", String.class, byte[].class).invoke(null, name, input);
    }

    private static URLClassLoader agent() throws Exception {
        return new URLClassLoader(new java.net.URL[]{new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL()}, null);
    }

    private static byte[] fixture(String owner, String field, int version) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(version, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, field, "I", null, null).visitEnd();
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "sample", "(I)V", null, null);
        method.visitCode(); method.visitVarInsn(Opcodes.ILOAD, 0);
        method.visitFieldInsn(Opcodes.PUTSTATIC, owner, field, "I");
        method.visitInsn(Opcodes.RETURN); method.visitMaxs(1, 1); method.visitEnd();
        writer.visitEnd(); return writer.toByteArray();
    }
}
