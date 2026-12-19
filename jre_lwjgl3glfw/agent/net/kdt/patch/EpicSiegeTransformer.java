package net.kdt.patch;

import net.kdt.patch.asm.*;

/** Epic Siege 0.6 reads the live ServerLevel while its chunk is still generating. */
public final class EpicSiegeTransformer implements Opcodes {
    private static final String EVENT = "net/minecraftforge/event/entity/living/LivingSpawnEvent$SpecialSpawn";
    private static final String RIDER = "com/esm/nightmare/MobBehavs/SpawnRideableMob";

    private EpicSiegeTransformer() { }

    public static byte[] transform(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] patched = {false};
        reader.accept(new ClassVisitor(ASM9, writer) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] errors) {
                MethodVisitor method = super.visitMethod(access, name, desc, sig, errors);
                if (!"onEntitySpawn".equals(name) || !("(L" + EVENT + ";)V").equals(desc)
                        || (access & ACC_STATIC) != 0) return method;
                return new MethodVisitor(ASM9, method) {
                    boolean chance;
                    Label skip;

                    @Override public void visitFieldInsn(int op, String owner, String field, String type) {
                        chance = op == GETSTATIC && "com/esm/nightmare/ESMConfig".equals(owner)
                                && "SpecialJockeyGenerationChance".equals(field);
                        super.visitFieldInsn(op, owner, field, type);
                    }

                    @Override public void visitJumpInsn(int op, Label target) {
                        skip = chance && op == IFGE ? target : null;
                        chance = false;
                        super.visitJumpInsn(op, target);
                    }

                    @Override public void visitTypeInsn(int op, String type) {
                        if (op == NEW && RIDER.equals(type) && skip != null) {
                            // Take the mod's existing no-jockey branch. Other spawn rules still run.
                            super.visitVarInsn(ALOAD, 1);
                            super.visitMethodInsn(INVOKEVIRTUAL, EVENT, "getLevel",
                                    "()Lnet/minecraft/world/level/LevelAccessor;", false);
                            super.visitTypeInsn(INSTANCEOF, "net/minecraft/server/level/WorldGenRegion");
                            super.visitJumpInsn(IFNE, skip);
                            patched[0] = true;
                        }
                        skip = null;
                        super.visitTypeInsn(op, type);
                    }
                };
            }
        }, 0);
        if (!patched[0]) return null;
        System.out.println("[Battly] Guarded Epic Siege mount checks during chunk generation");
        return writer.toByteArray();
    }
}
