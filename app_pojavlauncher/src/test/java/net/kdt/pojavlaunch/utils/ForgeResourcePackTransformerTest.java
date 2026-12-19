package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.*;
import java.io.File;
import java.net.URLClassLoader;
import java.util.*;
import static org.junit.Assert.*;

public class ForgeResourcePackTransformerTest {
    private static final String OWNER = "net/minecraftforge/resource/ResourcePackLoader";
    private static final String INFO = "net/minecraftforge/forgespi/language/IModFileInfo";
    private static final String FILE = "net/minecraftforge/forgespi/locating/IModFile";
    private static final String PACK = "net/minecraftforge/resource/PathPackResources";

    @Test public void absentTableUsesModFileAndPreservesInitializedTable() throws Exception {
        try (URLClassLoader agent = new URLClassLoader(new java.net.URL[]{
                new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL()}, null)) {
            java.lang.reflect.Method transform = agent.loadClass("net.kdt.patch.ForgeResourcePackTransformer").getMethod("transform", byte[].class);
            FixtureLoader loader = new FixtureLoader(agent);
            Class<?> packType = loader.define(PACK, object(PACK, false));
            Class<?> infoType = loader.define(INFO, object(INFO, true));
            ClassWriter file = new ClassWriter(0);
            file.visit(Opcodes.V17, Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT, FILE, null, "java/lang/Object", null);
            file.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getModFileInfo", "()L" + INFO + ";", null, null).visitEnd();
            file.visitEnd(); Class<?> fileType = loader.define(FILE, file.toByteArray());
            Object fallback = packType.getConstructor().newInstance();
            Object info = infoType.getConstructor().newInstance(); infoType.getField("pack").set(info, fallback);
            Object mod = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{fileType}, (p,m,a) -> info);
            Class<?> broken = loader.define(OWNER, fixture(true));
            try { broken.getMethod("lambda$getPackFor$0", fileType).invoke(null, mod); fail("Expected original null-table crash"); }
            catch (java.lang.reflect.InvocationTargetException expected) { assertTrue(expected.getCause() instanceof NullPointerException); }
            byte[] patched = (byte[])transform.invoke(null, (Object)fixture(true)); assertNotNull(patched);
            Class<?> fixed = new FixtureLoader(loader).define(OWNER, patched);
            java.lang.reflect.Method query = fixed.getMethod("lambda$getPackFor$0", fileType);
            assertSame(fallback, query.invoke(null, mod));
            assertNull(fixed.getField("modResourcePacks").get(null));
            Object cached = packType.getConstructor().newInstance();
            Map<Object,Object> packs = new IdentityHashMap<>(); packs.put(mod, cached);
            fixed.getField("modResourcePacks").set(null, packs);
            assertSame(cached, query.invoke(null, mod));
            assertSame(packs, fixed.getField("modResourcePacks").get(null));
            packs.clear(); assertNull(query.invoke(null, mod));
            assertNull(transform.invoke(null, (Object)fixture(false)));
        }
    }

    private static ClassWriter base(String owner) {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, owner, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(1,1); m.visitEnd(); return w;
    }
    private static byte[] object(String owner, boolean info) {
        ClassWriter w = base(owner);
        if (info) w.visitField(Opcodes.ACC_PUBLIC, "pack", "L" + PACK + ";", null, null).visitEnd();
        w.visitEnd(); return w.toByteArray();
    }
    private static byte[] fixture(boolean includeField) {
        ClassWriter w = base(OWNER);
        if (includeField) w.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "modResourcePacks", "Ljava/util/Map;", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "lambda$getPackFor$0", "(L" + FILE + ";)L" + PACK + ";", null, null);
        m.visitCode(); m.visitFieldInsn(Opcodes.GETSTATIC, OWNER, "modResourcePacks", "Ljava/util/Map;");
        m.visitVarInsn(Opcodes.ALOAD, 0); m.visitMethodInsn(Opcodes.INVOKEINTERFACE, "java/util/Map", "get", "(Ljava/lang/Object;)Ljava/lang/Object;", true);
        m.visitTypeInsn(Opcodes.CHECKCAST, PACK); m.visitInsn(Opcodes.ARETURN); m.visitMaxs(2, 1); m.visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "createPackForMod", "(L" + INFO + ";)L" + PACK + ";", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitFieldInsn(Opcodes.GETFIELD, INFO, "pack", "L" + PACK + ";");
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(1,1); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static class FixtureLoader extends ClassLoader {
        FixtureLoader(ClassLoader parent) { super(parent); }
        Class<?> define(String name, byte[] bytes) { return defineClass(name.replace('/', '.'), bytes, 0, bytes.length); }
    }
}
