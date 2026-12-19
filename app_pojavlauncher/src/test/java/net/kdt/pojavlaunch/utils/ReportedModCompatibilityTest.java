package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import org.objectweb.asm.*;
import java.io.*;
import java.net.*;
import java.util.*;
import static org.junit.Assert.*;

public class ReportedModCompatibilityTest {
    private static final String PLUGIN = "me/srrapero720/chloride/mixins/MixinPlugin";
    private static final String JEI = "mezz/jei/gui/overlay/IngredientListOverlay";
    private static final String SKIN = "net/minecraft/class_1071$1";
    private static final String KEY = "net/minecraft/class_1071$class_8686";
    private static final String PROPERTY = "com/mojang/authlib/properties/Property";
    private static final String TEXTURES = "com/mojang/authlib/minecraft/MinecraftProfileTextures";

    @Test public void epicSiegeSkipsOnlyMountsInWorldGeneration() throws Exception {
        try (URLClassLoader agent = agent()) {
            java.lang.reflect.Method patch = agent.loadClass("net.kdt.patch.EpicSiegeTransformer")
                    .getMethod("transform", byte[].class);
            assertNull(patch.invoke(null, spawnEvent("OtherChance")));
            byte[] patched = (byte[]) patch.invoke(null, spawnEvent("SpecialJockeyGenerationChance"));
            List<Label> jumps = new ArrayList<>();
            List<String> types = new ArrayList<>();
            new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] errors) {
                    if (!"onEntitySpawn".equals(name)) return null;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override public void visitTypeInsn(int opcode, String type) {
                            types.add(type);
                        }
                        @Override public void visitJumpInsn(int opcode, Label target) {
                            assertEquals(jumps.isEmpty() ? Opcodes.IFGE : Opcodes.IFNE, opcode);
                            jumps.add(target);
                        }
                    };
                }
            }, 0);
            assertEquals(Arrays.asList("net/minecraft/server/level/WorldGenRegion",
                    "com/esm/nightmare/MobBehavs/SpawnRideableMob"), types);
            assertEquals(2, jumps.size());
            assertSame(jumps.get(0), jumps.get(1));
        }
    }

    private static byte[] spawnEvent(String field) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "com/esm/nightmare/NightmareMain", null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "onEntitySpawn",
                "(Lnet/minecraftforge/event/entity/living/LivingSpawnEvent$SpecialSpawn;)V", null, null);
        method.visitCode();
        Label skip = new Label();
        method.visitFieldInsn(Opcodes.GETSTATIC, "com/esm/nightmare/ESMConfig", field, "I");
        method.visitJumpInsn(Opcodes.IFGE, skip);
        method.visitTypeInsn(Opcodes.NEW, "com/esm/nightmare/MobBehavs/SpawnRideableMob");
        method.visitInsn(Opcodes.POP);
        method.visitLabel(skip);
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test public void skipsOnlyTheIncompatibleJeiMixin() throws Exception {
        try (URLClassLoader agent = agent()) {
            java.lang.reflect.Method transform = agent.loadClass("net.kdt.patch.ChlorideJeiTransformer")
                    .getMethod("transform", ClassLoader.class, byte[].class);
            byte[] plugin = plugin();
            Map<String, byte[]> classes = new HashMap<>();
            classes.put(JEI, jei(false));
            String mixin = "me/srrapero720/chloride/mixins/impl/jei_rei_emi/JeiOverlayMixin";
            ClassWriter oldMixin = base(mixin);
            FieldVisitor shadow = oldMixin.visitField(Opcodes.ACC_PRIVATE, "configButton", "Lmezz/jei/gui/elements/GuiIconToggleButton;", null, null);
            shadow.visitAnnotation("Lorg/spongepowered/asm/mixin/Shadow;", false).visitEnd();
            shadow.visitEnd(); oldMixin.visitEnd();
            classes.put(mixin, oldMixin.toByteArray());
            FixtureLoader loader = new FixtureLoader(agent, classes);
            byte[] patched = (byte[]) transform.invoke(null, loader, plugin);
            assertNotNull(patched);
            Class<?> type = loader.define(PLUGIN, patched);
            Object instance = type.getConstructor().newInstance();
            java.lang.reflect.Method apply = type.getMethod("shouldApplyMixin", String.class, String.class);
            assertEquals(false, apply.invoke(instance, JEI.replace('/', '.'),
                    "me.srrapero720.chloride.mixins.impl.jei_rei_emi.JeiOverlayMixin"));
            assertEquals(true, apply.invoke(instance, "other.Target", "other.Mixin"));
            classes.put(JEI, jei(true));
            assertNull(transform.invoke(null, loader, plugin));
            classes.put(JEI, jei(false));
            classes.put(mixin, simple(mixin));
            assertNull(transform.invoke(null, loader, plugin));
            classes.clear();
            assertNull(transform.invoke(null, loader, plugin));
        }
    }

    @Test public void fabricMissingSkinUsesExistingSignedResolverAndPreservesExistingTextures() throws Exception {
        String previous = System.getProperty("battly.api.url");
        ClassLoader previousLoader = Thread.currentThread().getContextClassLoader();
        try (URLClassLoader agent = agent()) {
            Map<String, byte[]> classes = new HashMap<>();
            classes.put(KEY, key());
            classes.put(PROPERTY, simple(PROPERTY));
            classes.put(TEXTURES, textures());
            classes.put("com/battlylauncher/injector/v2/SkinPropertyResolver", resolver());
            FixtureLoader loader = new FixtureLoader(agent, classes);
            java.lang.reflect.Method transform = agent.loadClass("net.kdt.patch.BattlySkinTransformer")
                    .getMethod("transform", ClassLoader.class, byte[].class);
            System.clearProperty("battly.api.url");
            assertNull(transform.invoke(null, loader, skin()));
            System.setProperty("battly.api.url", "https://api.battlylauncher.com");
            byte[] patched = (byte[]) transform.invoke(null, loader, skin());
            assertNotNull(patched);
            Class<?> skin = loader.define(SKIN, patched);
            Thread.currentThread().setContextClassLoader(loader);
            Class<?> property = loader.loadClass(PROPERTY.replace('/', '.'));
            Class<?> key = loader.loadClass(KEY.replace('/', '.'));
            java.lang.reflect.Method load = skin.getMethod("method_54647", key, Object.class);
            Object missing = key.getConstructor(property).newInstance(new Object[]{null});
            Object result = load.invoke(null, missing, null);
            assertNotNull(result);
            Object existingProperty = property.getConstructor().newInstance();
            Object present = key.getConstructor(property).newInstance(existingProperty);
            result = load.invoke(null, present, null);
            assertSame(existingProperty, result.getClass().getField("property").get(result));
            classes.remove("com/battlylauncher/injector/v2/SkinPropertyResolver");
            assertNull(transform.invoke(null, new FixtureLoader(agent, classes), skin()));
        } finally {
            Thread.currentThread().setContextClassLoader(previousLoader);
            if (previous == null) System.clearProperty("battly.api.url"); else System.setProperty("battly.api.url", previous);
        }
    }

    private static URLClassLoader agent() throws Exception {
        return new URLClassLoader(new URL[]{new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar").toURI().toURL()}, null);
    }
    private static ClassWriter base(String name) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(0, 0); m.visitEnd();
        return w;
    }
    private static byte[] simple(String name) { ClassWriter w = base(name); w.visitEnd(); return w.toByteArray(); }
    private static byte[] plugin() {
        ClassWriter w = base(PLUGIN);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "shouldApplyMixin", "(Ljava/lang/String;Ljava/lang/String;)Z", null, null);
        m.visitCode(); m.visitInsn(Opcodes.ICONST_1); m.visitInsn(Opcodes.IRETURN); m.visitMaxs(0, 0); m.visitEnd(); w.visitEnd();
        return w.toByteArray();
    }
    private static byte[] jei(boolean supported) {
        ClassWriter w = base(JEI);
        w.visitField(Opcodes.ACC_PRIVATE, "configButton", supported
                ? "Lmezz/jei/gui/elements/GuiIconToggleButton;" : "Lmezz/jei/gui/elements/IconButton;", null, null).visitEnd();
        w.visitEnd(); return w.toByteArray();
    }
    private static byte[] key() {
        ClassWriter w = base(KEY);
        w.visitField(Opcodes.ACC_PUBLIC, "value", "L" + PROPERTY + ";", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(L" + PROPERTY + ";)V", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitMethodInsn(Opcodes.INVOKESPECIAL, KEY, "<init>", "()V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0); m.visitVarInsn(Opcodes.ALOAD, 1); m.visitFieldInsn(Opcodes.PUTFIELD, KEY, "value", "L" + PROPERTY + ";");
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(0, 0); m.visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "comp_2011", "()L" + PROPERTY + ";", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitFieldInsn(Opcodes.GETFIELD, KEY, "value", "L" + PROPERTY + ";");
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(0, 0); m.visitEnd();
        m = w.visitMethod(Opcodes.ACC_PUBLIC, "comp_2010", "()Ljava/util/UUID;", null, null);
        m.visitCode(); m.visitLdcInsn("00000000-0000-0000-0000-000000000001");
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "java/util/UUID", "fromString", "(Ljava/lang/String;)Ljava/util/UUID;", false);
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(0, 0); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static byte[] textures() {
        ClassWriter w = base(TEXTURES);
        w.visitField(Opcodes.ACC_PUBLIC, "property", "L" + PROPERTY + ";", null, null).visitEnd();
        w.visitEnd(); return w.toByteArray();
    }
    private static byte[] skin() {
        ClassWriter w = base(SKIN);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "method_54647", "(L" + KEY + ";Ljava/lang/Object;)L" + TEXTURES + ";", null, null);
        m.visitCode(); m.visitVarInsn(Opcodes.ALOAD, 0); m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, KEY, "comp_2011", "()L" + PROPERTY + ";", false);
        m.visitVarInsn(Opcodes.ASTORE, 2); Label present = new Label(); m.visitVarInsn(Opcodes.ALOAD, 2); m.visitJumpInsn(Opcodes.IFNONNULL, present);
        m.visitInsn(Opcodes.ACONST_NULL); m.visitInsn(Opcodes.ARETURN); m.visitLabel(present);
        m.visitTypeInsn(Opcodes.NEW, TEXTURES); m.visitInsn(Opcodes.DUP); m.visitMethodInsn(Opcodes.INVOKESPECIAL, TEXTURES, "<init>", "()V", false);
        m.visitInsn(Opcodes.DUP); m.visitVarInsn(Opcodes.ALOAD, 2); m.visitFieldInsn(Opcodes.PUTFIELD, TEXTURES, "property", "L" + PROPERTY + ";");
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(0, 0); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static byte[] resolver() {
        ClassWriter w = base("com/battlylauncher/injector/v2/SkinPropertyResolver");
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "resolve", "(Ljava/lang/Object;Ljava/util/UUID;)Ljava/lang/Object;", null, null);
        m.visitCode(); m.visitTypeInsn(Opcodes.NEW, PROPERTY); m.visitInsn(Opcodes.DUP); m.visitMethodInsn(Opcodes.INVOKESPECIAL, PROPERTY, "<init>", "()V", false);
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(0, 0); m.visitEnd(); w.visitEnd(); return w.toByteArray();
    }
    private static final class FixtureLoader extends ClassLoader {
        private final Map<String, byte[]> classes;
        FixtureLoader(ClassLoader parent, Map<String, byte[]> classes) { super(parent); this.classes = classes; }
        Class<?> define(String name, byte[] bytes) { return defineClass(name.replace('/', '.'), bytes, 0, bytes.length); }
        @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classes.get(name.replace('.', '/'));
            if (bytes == null) throw new ClassNotFoundException(name);
            return define(name, bytes);
        }
        @Override public InputStream getResourceAsStream(String name) {
            byte[] bytes = classes.get(name.replace(".class", ""));
            return bytes == null ? super.getResourceAsStream(name) : new ByteArrayInputStream(bytes);
        }
    }
}
