package net.kdt.patch;

import java.io.InputStream;
import java.util.UUID;
import net.kdt.patch.asm.*;

public final class BattlySkinTransformer {
    private static final String SKIN = "net/minecraft/class_1071$1";
    private static final String KEY = "net/minecraft/class_1071$class_8686";
    private static final String PROPERTY = "com/mojang/authlib/properties/Property";
    private static final String RESOLVER = "com.battlylauncher.injector.v2.SkinPropertyResolver";

    private BattlySkinTransformer() { }

    public static byte[] transform(ClassLoader loader, byte[] original) {
        if (loader == null || System.getProperty("battly.api.url") == null) return null;
        final boolean[] keyShape = {false, false};
        try (InputStream resolver = loader.getResourceAsStream(RESOLVER.replace('.', '/') + ".class");
             InputStream key = loader.getResourceAsStream(KEY + ".class")) {
            if (resolver == null || key == null) return null;
            ClassReader record = new ClassReader(key);
            if (!KEY.equals(record.getClassName())) return null;
            record.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                    if ((access & Opcodes.ACC_STATIC) != 0) return null;
                    if ("comp_2010".equals(name) && "()Ljava/util/UUID;".equals(desc)) keyShape[0] = true;
                    if ("comp_2011".equals(name) && ("()L" + PROPERTY + ";").equals(desc)) keyShape[1] = true;
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (Exception unsupported) { return null; }
        if (!keyShape[0] || !keyShape[1]) return null;
        ClassReader reader = new ClassReader(original);
        if (!SKIN.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, exceptions);
                if ((access & Opcodes.ACC_STATIC) == 0 || !desc.startsWith("(L" + KEY + ";")
                        || !desc.endsWith(")Lcom/mojang/authlib/minecraft/MinecraftProfileTextures;")) return method;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
                        super.visitMethodInsn(opcode, owner, name, desc, isInterface);
                        if (opcode != Opcodes.INVOKEVIRTUAL || !KEY.equals(owner) || !"comp_2011".equals(name)
                                || !("()L" + PROPERTY + ";").equals(desc)) return;
                        super.visitVarInsn(Opcodes.ALOAD, 0);
                        super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, KEY, "comp_2010", "()Ljava/util/UUID;", false);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "net/kdt/patch/BattlySkinTransformer", "resolveMissing",
                                "(Ljava/lang/Object;Ljava/util/UUID;)Ljava/lang/Object;", false);
                        super.visitTypeInsn(Opcodes.CHECKCAST, PROPERTY);
                        changed[0] = true;
                    }
                };
            }
        }, 0);
        if (!changed[0]) return null;
        System.out.println("[Battly] Fabric skin cache can resolve missing LAN skin properties through the signed Battly injector.");
        return writer.toByteArray();
    }

    public static Object resolveMissing(Object property, UUID profileId) {
        if (property != null || profileId == null) return property;
        try {
            Class<?> resolver = Class.forName(RESOLVER, true, Thread.currentThread().getContextClassLoader());
            return resolver.getMethod("resolve", Object.class, UUID.class).invoke(null, null, profileId);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return property;
        }
    }
}
