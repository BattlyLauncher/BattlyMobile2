package net.kdt.patch;

import net.kdt.patch.asm.ClassReader;
import net.kdt.patch.asm.ClassVisitor;
import net.kdt.patch.asm.ClassWriter;
import net.kdt.patch.asm.FieldVisitor;
import net.kdt.patch.asm.MethodVisitor;
import net.kdt.patch.asm.Opcodes;

public final class GraphicsCrashTransformer {
    static final String END_DAY_HUD = "com/endofdays/client/render/gui/EndDayTimeDayHudRender";
    static final String VULKAN = "net/vulkanmod/vulkan/Renderer";
    static final String SODIUM = "net/caffeinemc/mods/sodium/client/gpu/arena/staging/MojangStagingBuffer";
    static final String SDL_INIT = "org/lwjgl/sdl/SDLInit";
    static final String SPV = "org/lwjgl/util/shaderc/SPV";
    static final String SPV_FUNCTIONS = SPV + "$Functions";
    private static final String LIST = "java/util/ArrayList";
    private static final String SEMAPHORES = "renderFinishedSemaphores";

    private GraphicsCrashTransformer() { }

    static byte[] allowMissingSpirvTooling(String className, byte[] original) {
        ClassReader reader = new ClassReader(original);
        if (!className.equals(reader.getClassName())) return null;
        boolean resolving = SPV_FUNCTIONS.equals(className);
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] errors) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, errors);
                if (resolving && !"<clinit>".equals(name)) return method;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    private String symbol;

                    @Override
                    public void visitLdcInsn(Object value) {
                        symbol = value instanceof String ? (String) value : null;
                        super.visitLdcInsn(value);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if (resolving && symbol != null && symbol.startsWith("spv")
                                && isOptionalSpirvTool(symbol.substring(3))
                                && opcode == Opcodes.INVOKESTATIC && "org/lwjgl/system/APIUtil".equals(owner)
                                && "apiGetFunctionAddress".equals(name)
                                && "(Lorg/lwjgl/system/FunctionProvider;Ljava/lang/String;)J".equals(desc)) {
                            name = "apiGetFunctionAddressOptional";
                            desc = "(Lorg/lwjgl/system/SharedLibrary;Ljava/lang/String;)J";
                            changed[0] = true;
                        }
                        symbol = null;
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String desc) {
                        super.visitFieldInsn(opcode, owner, name, desc);
                        // LWJGL's normal wrappers do not check every function pointer before JNI.
                        if (!resolving && opcode == Opcodes.GETSTATIC && SPV_FUNCTIONS.equals(owner)
                                && "J".equals(desc) && isOptionalSpirvTool(name)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/lwjgl/system/Checks",
                                    "check", "(J)J", false);
                            changed[0] = true;
                        }
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    private static boolean isOptionalSpirvTool(String name) {
        return name.equals("SoftwareVersionString") || name.equals("SoftwareVersionDetailsString")
                || name.startsWith("ReducerOptions") || name.startsWith("FuzzerOptions");
    }

    static byte[] prepareSdlBeforeInit(byte[] original) {
        ClassReader reader = new ClassReader(original);
        if (!SDL_INIT.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] changed = {false};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, exceptions);
                if (!"SDL_Init".equals(name) || !"(I)Z".equals(desc) || (access & Opcodes.ACC_STATIC) == 0) return method;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override
                    public void visitCode() {
                        super.visitCode();
                        // Use the SDL instance resolved by LWJGL in the embedded JVM.
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "org/lwjgl/sdl/SDLMain",
                                "SDL_SetMainReady", "()V", false);
                        changed[0] = true;
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }

    public static byte[] transform(String className, byte[] original, boolean safeSodiumStaging) {
        boolean vulkan = VULKAN.equals(className);
        if (!vulkan && !(SODIUM.equals(className) && safeSodiumStaging)) return null;
        ClassReader reader = new ClassReader(LwjglPatchAgent.makeAsm96Readable(original));
        if (!className.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, 0);
        boolean[] hasSemaphores = {false};
        int[] changes = {0};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String name, String signature,
                              String parent, String[] interfaces) {
                super.visit(LwjglPatchAgent.readClassVersion(original), access, name, signature, parent, interfaces);
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if (SEMAPHORES.equals(name) && ("L" + LIST + ";").equals(descriptor)
                        && (access & Opcodes.ACC_STATIC) == 0) hasSemaphores[0] = true;
                return super.visitField(access, name, descriptor, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                MethodVisitor method = super.visitMethod(access, name, descriptor, signature, exceptions);
                boolean target = vulkan
                        ? hasSemaphores[0] && (access & Opcodes.ACC_STATIC) == 0
                                && "destroySyncObjects".equals(name) && "()V".equals(descriptor)
                        : "<init>".equals(name) && "(I)V".equals(descriptor);
                if (!target) return method;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if (vulkan && opcode == Opcodes.INVOKEVIRTUAL && "getImagesNum".equals(name)
                                && "()I".equals(desc) && "net/vulkanmod/vulkan/framebuffer/SwapChain".equals(owner)) {
                            // The swapchain has been recreated; the list still belongs to the old one.
                            super.visitInsn(Opcodes.POP);
                            super.visitVarInsn(Opcodes.ALOAD, 0);
                            super.visitFieldInsn(Opcodes.GETFIELD, VULKAN, SEMAPHORES, "L" + LIST + ";");
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, LIST, "size", "()I", false);
                            changes[0]++;
                        } else if (!vulkan && (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE)
                                && "persistentMapping".equals(name) && "()Z".equals(desc)
                                && owner.startsWith("com/mojang/") && owner.endsWith("DeviceFeatures")) {
                            // Select Sodium's own writeToBuffer fallback, not a fake successful fence.
                            super.visitInsn(Opcodes.POP);
                            super.visitInsn(Opcodes.ICONST_0);
                            changes[0]++;
                        } else {
                            super.visitMethodInsn(opcode, owner, name, desc, itf);
                        }
                    }
                };
            }
        }, 0);
        if (changes[0] != 1) return null;
        System.out.println(vulkan ? "[Battly] VulkanMod releases the original swapchain semaphores."
                : "[Battly] Sodium uses non-persistent staging on this MobileGlues profile.");
        return writer.toByteArray();
    }

    // End of Days 2.5.2.8.8 passes its default "0xFFFFFF" to TextColor.parseColor,
    // then requires a non-null result on every frame. Leave the pack's config intact.
    static byte[] fixDayHudColor(byte[] original) {
        ClassReader reader = new ClassReader(original);
        if (!END_DAY_HUD.equals(reader.getClassName())) return null;
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        int[] changes = {0};
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] errors) {
                MethodVisitor method = super.visitMethod(access, name, desc, signature, errors);
                if (!"render".equals(name) || !desc.equals("(Lnet/minecraftforge/client/gui/overlay/ForgeGui;"
                        + "Lnet/minecraft/client/gui/GuiGraphics;FII)V")) return method;
                return new MethodVisitor(Opcodes.ASM9, method) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if (opcode == Opcodes.INVOKESTATIC && "net/minecraft/network/chat/TextColor".equals(owner)
                                && "m_131268_".equals(name)
                                && "(Ljava/lang/String;)Lnet/minecraft/network/chat/TextColor;".equals(desc)) {
                            super.visitLdcInsn("0x");
                            super.visitLdcInsn("#");
                            super.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/String", "replace",
                                    "(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Ljava/lang/String;", false);
                            changes[0]++;
                        }
                        super.visitMethodInsn(opcode, owner, name, desc, itf);
                    }
                };
            }
        }, 0);
        return changes[0] == 1 ? writer.toByteArray() : null;
    }
}
