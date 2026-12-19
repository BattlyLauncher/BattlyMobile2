package net.kdt.pojavlaunch.utils;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.*;
import static org.objectweb.asm.Opcodes.*;

public class PhysicsModSupportTest {
    private static final String LOADER = "de/fabmax/physxjni/Loader";
    private static final String MOD = "net/diebuddies/physics/PhysicsMod.class";
    private static final String LINUX = "de/fabmax/physxjni/linux/libPhysXJniBindings_64.so";
    private static final String CORE = "META-INF/jarjar/physx-jni-2.5.1.jar";
    private static final String NATIVES = "META-INF/jarjar/physx-jni-natives-linux-2.5.1.jar";
    private static final String JNI_0415 = "libbattly_physx_0_4_15.so";
    private static final String JNI_110 = "libbattly_physx_1_1_0.so";
    private static final String OLD = "libbattly_physx_2_3_2.so";
    private static final String NEW = "libbattly_physx_2_5_1.so";
    private static final String SCENE = "libbattly_physx_scene_2_5_1.so";
    private static final String PATH = "battly.physx.path";
    private static final String VERSION = "battly.physx.binding";

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void selectsByLoaderDigestOnly() throws Exception {
        File legacy = temp.newFile(JNI_0415);
        File classic = temp.newFile(JNI_110);
        File old = temp.newFile(OLD);
        File latest = temp.newFile(NEW);
        temp.newFile(SCENE);
        // Same mod release, different Minecraft targets: use the embedded loader, not the filename.
        checkBinding("d3068b6b96d8f4e4571b63293d6d8468e4c6671ab4e8b3f4c2ec4b82419114e8", "0.4.15", legacy);
        checkBinding("76689b8d43d0741db64496c922b59991a77191b6e1bcd3a8e74ea619be9047b9", "1.0.0", classic);
        checkBinding("131ba322e0fa0a1e9b31515bf5d8173ef2fd1293816138b1740dce72e0ccde62", "1.0.0", classic);
        checkBinding("93df89d8c6b49ae925535c7c31ca7385fc9e60e06886e14c67d11c6a6e4aa0eb", "1.1.0", classic);
        checkBinding("28b9872bdfabc4cd774d91560014aff9759a4e527e47b2ce25bd9c7ef96372d2", "1.1.0", classic);
        checkBinding("2687df6076934c979eab15ea76635a34c13ae2f8e7211bd4fc71833aa1fd05df", "2.2.2", old);
        checkBinding("94e0d87826aa78f628de910bf616e35eb1081a7da6abb5efd543c03f14db430a", "2.3.2", old);
        checkBinding("e18e692911a25f1162e2ffe96a8ed0dadd1994c177525fffb941782bb6166a9a", "2.3.2", old);
        checkBinding("df57ee6db1d9309aa1d97b66dd7cd0ae62439277eb9eca9e71ee9c74bde84208", "2.5.1", latest);
        checkBinding("4e24a87bc513f435a8465386f10fc7a14c7335b5f2036da2dbf38d5e129ee3eb", "2.5.1", latest);
        // Whole JAR hash, not Loader.class.
        assertNull(PhysicsModSupport.bindingVersion("06881a40522ac0db7deda449b5e64d54bda0fd76c24b460fcc9d61d514e0e3ed"));
    }

    private void checkBinding(String digest, String version, File expected) throws Exception {
        String actual = PhysicsModSupport.bindingVersion(digest);
        assertEquals(digest, version, actual);
        PhysicsModSupport scan = new PhysicsModSupport(temp.getRoot(), 29);
        seedBinding(scan, actual);
        assertEquals(expected, scan.library());
        PhysicsModSupport androidN = new PhysicsModSupport(temp.getRoot(), 24);
        seedBinding(androidN, actual);
        assertEquals("2.5.1".equals(version) ? null : expected, androidN.library());
        PhysicsModSupport beforeQ = new PhysicsModSupport(temp.getRoot(), 28);
        seedBinding(beforeQ, actual);
        assertEquals("2.5.1".equals(version) ? null : expected, beforeQ.library());
        PhysicsModSupport beforeN = new PhysicsModSupport(temp.getRoot(), 23);
        seedBinding(beforeN, actual);
        assertNull(beforeN.library());
        PhysicsModSupport largePages = new PhysicsModSupport(temp.getRoot(), 36, 16384);
        seedBinding(largePages, actual);
        assertEquals(expected, largePages.library());
        PhysicsModSupport unknownPages = new PhysicsModSupport(temp.getRoot(), 36, 65536);
        seedBinding(unknownPages, actual);
        assertNull(unknownPages.library());
    }

    // Isolate library selection without embedding a real Loader.class in the test suite.
    private static void seedBinding(PhysicsModSupport scan, String version) throws Exception {
        Field binding = PhysicsModSupport.class.getDeclaredField("binding");
        binding.setAccessible(true);
        binding.set(scan, version);
    }

    @Test
    public void adaptersAndMultipleProvidersBlockSelectionInEitherOrder() throws Exception {
        File desktop = jar(LOADER + ".class", MOD, LINUX);
        File duplicate = jar(LOADER + ".class", MOD, LINUX);
        File foreign = jar(LOADER + ".class");
        temp.newFile(NEW);
        PhysicsModSupport single = inspect(desktop);
        assertNull(single.binding());
        assertNull(single.library());
        assertTrue(single.needsAdapter());
        seedBinding(single, "2.3.2");
        assertNull(single.library());
        assertTrue(single.needsAdapter());
        seedBinding(single, "2.5.1");
        assertNull(single.library());
        temp.newFile(SCENE);
        assertNotNull(single.library());
        assertFalse(single.needsAdapter());

        for (File blocker : Arrays.asList(duplicate, foreign,
                jar("ca/dnamobile/physicsdroid/PhysicsDroidBootstrap.class"),
                jar("ca/dnamobile/physicsdroid/PhysicsDroid.class"),
                jar("ca/dnamobile/physicsdroid/"))) {
            for (PhysicsModSupport scan : Arrays.asList(inspect(desktop, blocker), inspect(blocker, desktop))) {
                assertFalse(scan.needsAdapter());
                seedBinding(scan, "2.5.1");
                assertNull(scan.library());
            }
        }
        assertFalse(inspect(jar(LOADER + ".class", MOD)).needsAdapter());
    }

    private PhysicsModSupport inspect(File... files) throws Exception {
        PhysicsModSupport scan = new PhysicsModSupport(temp.getRoot(), 36);
        for (File file : files) {
            try (JarFile jar = new JarFile(file)) {
                scan.inspect(jar);
            }
        }
        return scan;
    }

    private File jar(String... entries) throws Exception {
        File file = temp.newFile();
        try (JarOutputStream out = new JarOutputStream(new FileOutputStream(file))) {
            for (String name : entries) {
                out.putNextEntry(new JarEntry(name));
                if (name.endsWith("/libPhysXJniBindings_64.so")) out.write(elf(62));
                if (name.equals(LOADER + ".class")) out.write(loader("2.5.1", ACC_STATIC));
                out.closeEntry();
            }
        }
        return file;
    }

    private static byte[] elf(int machine) {
        byte[] header = new byte[20];
        header[0] = 127;
        header[1] = 'E';
        header[2] = 'L';
        header[3] = 'F';
        header[4] = 2;
        header[5] = 1;
        header[18] = (byte) machine;
        return header;
    }

    @Test
    public void recognizesLegacyDesktopLayoutsWithoutGuessingUnknownBindings() throws Exception {
        for (String root : Arrays.asList("linux64", "linux")) {
            PhysicsModSupport scan = inspect(jar(LOADER + ".class", MOD, root + "/libPhysXJniBindings_64.so"));
            assertNull(scan.binding());
            assertNull(scan.library());
            assertTrue(root, scan.needsAdapter());
        }
    }

    @Test
    public void partialOrUnverifiedJarJarBlocksOtherProvidersInEitherOrder() throws Exception {
        File desktop = jar(LOADER + ".class", MOD, LINUX);
        temp.newFile(NEW);
        temp.newFile(SCENE);
        for (File invalid : Arrays.asList(jar(MOD, CORE), jar(MOD, NATIVES), jar(CORE, NATIVES),
                jar(MOD, CORE, NATIVES), jar(MOD, CORE, NATIVES, LOADER + ".class", LINUX),
                jar(MOD, CORE, NATIVES, "META-INF/jarjar/physx-jni-2.3.2.jar"))) {
            for (PhysicsModSupport scan : Arrays.asList(inspect(invalid),
                    inspect(desktop, invalid), inspect(invalid, desktop))) {
                assertNull(scan.binding());
                assertFalse(scan.needsAdapter());
                seedBinding(scan, "2.5.1");
                assertNull(scan.library());
            }
        }
    }

    @Test
    public void rejectsOversizeNestedCoreBeforeInflatingIt() throws Exception {
        File sample = temp.newFile();
        try (JarOutputStream out = new JarOutputStream(new FileOutputStream(sample))) {
            out.putNextEntry(new JarEntry(MOD));
            out.closeEntry();
            out.putNextEntry(new JarEntry(CORE));
            out.write(new byte[1024 * 1024 + 1]);
            out.closeEntry();
            out.putNextEntry(new JarEntry(NATIVES));
            out.closeEntry();
        }
        PhysicsModSupport scan = inspect(sample);
        assertNull(scan.binding());
        assertFalse(scan.needsAdapter());
    }

    @Test
    public void scansLocalMatrixWithoutLoadingMods() throws Exception {
        String dirs = System.getProperty("physx.jars", System.getenv("PHYSX_JARS"));
        Assume.assumeTrue(dirs != null && !dirs.trim().isEmpty());
        for (String lib : Arrays.asList(JNI_0415, JNI_110, OLD, NEW, SCENE)) temp.newFile(lib);
        for (String dir : dirs.split(File.pathSeparator)) {
            File[] samples = new File(dir).listFiles((parent, name) ->
                    name.startsWith("physics-mod-") && name.endsWith(".jar"));
            assertNotNull(dir, samples);
            int checked = 0;
            for (File sample : samples) {
                try (JarFile jar = new JarFile(sample, false)) {
                    if (jar.getJarEntry("com/badlogic/gdx/physics/bullet/Bullet.class") != null
                            && jar.getJarEntry(LOADER + ".class") == null) continue;
                    checkSample(jar);
                    checked++;
                }
            }
            assertTrue("No PhysX samples in " + dir, checked > 0);
        }
    }

    private void checkSample(JarFile jar) throws Exception {
        String name = jar.getName();
        PhysicsModSupport scan = new PhysicsModSupport(temp.getRoot(), 36);
        scan.inspect(jar);
        JarEntry entry = jar.getJarEntry(LOADER + ".class");
        if (entry == null) {
            // Forge 26.x can package PhysX in JarJar instead of exposing a top-level loader.
            assertNotNull(name, jar.getJarEntry(CORE));
            assertNotNull(name, jar.getJarEntry(NATIVES));
            assertEquals(name, "2.5.1", scan.binding());
            assertEquals(name, new File(temp.getRoot(), NEW), scan.library());
            assertEquals(name, PhysicsModPerformance.matchesConfig(jar), scan.hasKnownConfig());
            assertFalse(name, scan.needsAdapter());
            assertNull(name, scan.legacyModFile());
            scan.inspect(jar);
            assertNull(name, scan.library());
            assertFalse(name, scan.needsAdapter());
            return;
        }
        String[] version = new String[1];
        try (InputStream input = jar.getInputStream(entry)) {
            new ClassReader(input).accept(new ClassVisitor(ASM9) {
                @Override public FieldVisitor visitField(int access, String field,
                        String desc, String signature, Object value) {
                    if ("version".equals(field)) version[0] = (String) value;
                    return null;
                }
            }, ClassReader.SKIP_CODE);
        }
        assertNotNull(name, version[0]);
        String expected;
        switch (version[0]) {
            case "0.4.15": expected = JNI_0415; break;
            case "1.0.0":
            case "1.1.0": expected = JNI_110; break;
            case "2.2.2":
            case "2.3.2": expected = OLD; break;
            case "2.5.1": expected = NEW; break;
            default: throw new AssertionError(name + ": unexpected binding " + version[0]);
        }
        assertEquals(name, version[0], scan.binding());
        assertEquals(name, new File(temp.getRoot(), expected), scan.library());
        assertFalse(name, scan.needsAdapter());
        // Native compatibility does not imply a known settings schema.
        assertEquals(name, PhysicsModPerformance.matchesConfig(jar), scan.hasKnownConfig());
        if ("1.1.0".equals(version[0])) {
            assertEquals(name, new File(name), scan.legacyModFile());
            PhysicsModSupport missing = new PhysicsModSupport(temp.newFolder(), 36);
            missing.inspect(jar, false);
            assertEquals(name, "1.1.0", missing.binding());
            assertNull(name, missing.legacyModFile());
            try (JarFile adapter = new JarFile(jar("ca/dnamobile/physicsdroid/PhysicsDroid.class"))) {
                scan.inspect(adapter);
            }
            assertNull(name, scan.legacyModFile());
        } else {
            assertNull(name, scan.legacyModFile());
        }
    }

    @Test
    public void legacyLoadersMarkLoadedBeforeThreadManagerReenters() throws Exception {
        String path = System.getProperty(PATH);
        String version = System.getProperty(VERSION);
        String arch = System.getProperty("os.arch");
        File agent = new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar");
        try (URLClassLoader classes = new URLClassLoader(new URL[]{agent.toURI().toURL()}, null)) {
            Method transform = classes.loadClass("net.kdt.patch.PhysXNativeTransformer")
                    .getMethod("transform", String.class, byte[].class);
            System.setProperty("os.arch", "arm64");
            File legacy = temp.newFile(JNI_0415);
            File classic = temp.newFile(JNI_110);
            Files.write(legacy.toPath(), elf(183));
            Files.write(classic.toPath(), elf(183));
            for (File library : Arrays.asList(legacy, classic)) {
                String binding = library.equals(legacy) ? "0.4.15" : "1.1.0";
                byte[] original = loader(binding, ACC_STATIC);
                System.setProperty(VERSION, binding);
                System.setProperty(PATH, (library.equals(legacy) ? classic : legacy).getAbsolutePath());
                assertNull(binding, transform.invoke(null, LOADER, original));
                System.setProperty(PATH, library.getAbsolutePath());
                byte[] patched = (byte[]) transform.invoke(null, LOADER, original);
                assertNotNull(binding, patched);
                assertLoadInstructions(patched, true, library.getAbsolutePath());
            }
        } finally {
            restore(PATH, path);
            restore(VERSION, version);
            restore("os.arch", arch);
        }
    }

    @Test
    public void patchesOnlyMatchingStaticLoaderAndArm64Library() throws Exception {
        File so = temp.newFile(OLD);
        Files.write(so.toPath(), elf(183));
        byte[] original = loader("2.3.2", ACC_STATIC);
        String path = System.getProperty(PATH);
        String version = System.getProperty(VERSION);
        String arch = System.getProperty("os.arch");
        File agent = new File("src/main/assets/components/lwjgl3/lwjgl-patch-agent.jar");
        try (URLClassLoader classes = new URLClassLoader(new URL[]{agent.toURI().toURL()}, null)) {
            Method transform = classes.loadClass("net.kdt.patch.PhysXNativeTransformer")
                    .getMethod("transform", String.class, byte[].class);
            System.setProperty("os.arch", "aarch64");
            System.setProperty(PATH, so.getAbsolutePath());
            System.setProperty(VERSION, "2.3.2");
            byte[] patched = (byte[]) transform.invoke(null, LOADER, original);
            assertNotNull(patched);
            assertLoadInstructions(patched, false, so.getAbsolutePath());

            assertNull(transform.invoke(null, "other/Loader", original));
            assertNull(transform.invoke(null, LOADER, loader("2.2.2", ACC_STATIC)));
            assertNull(transform.invoke(null, LOADER, loader("2.3.2", 0)));
            System.setProperty(VERSION, "2.9.9");
            assertNull(transform.invoke(null, LOADER, loader("2.9.9", ACC_STATIC)));
            System.clearProperty(VERSION);
            assertNull(transform.invoke(null, LOADER, original));
            System.setProperty(VERSION, "2.3.2");
            System.setProperty("os.arch", "amd64");
            assertNull(transform.invoke(null, LOADER, original));
            System.setProperty("os.arch", "aarch64");
            System.clearProperty(PATH);
            assertNull(transform.invoke(null, LOADER, original));
            File wrong = temp.newFile(NEW);
            Files.write(wrong.toPath(), elf(183));
            System.setProperty(PATH, wrong.getAbsolutePath());
            assertNull(transform.invoke(null, LOADER, original));
            System.setProperty(PATH, so.getAbsolutePath());
            Files.write(so.toPath(), elf(62));
            assertNull(transform.invoke(null, LOADER, original));

            System.setProperty(PATH, wrong.getAbsolutePath());
            System.setProperty(VERSION, "2.5.1");
            byte[] recent = loader("2.5.1", ACC_STATIC);
            assertNull(transform.invoke(null, LOADER, recent));
            File scene = temp.newFile(SCENE);
            Files.write(scene.toPath(), elf(62));
            assertNull(transform.invoke(null, LOADER, recent));
            Files.write(scene.toPath(), elf(183));
            assertLoadInstructions((byte[]) transform.invoke(null, LOADER, recent), false,
                    wrong.getAbsolutePath(), scene.getAbsolutePath());
            System.setProperty(PATH, so.getAbsolutePath());
            System.setProperty(VERSION, "2.2.2");
            Files.write(so.toPath(), elf(183));
            assertLoadInstructions((byte[]) transform.invoke(null, LOADER, loader("2.2.2", ACC_STATIC)),
                    false, so.getAbsolutePath());
            String flags = "physx/physics/PxSceneFlagEnum";
            ClassWriter stub = new ClassWriter(0);
            stub.visit(V1_8, ACC_PUBLIC, flags, null, "java/lang/Object", null);
            stub.visitEnd();
            byte[] replacement = (byte[]) transform.invoke(null, flags, stub.toByteArray());
            assertEquals(flags, new ClassReader(replacement).getClassName());
            System.setProperty(VERSION, "2.3.2");
            assertNull(transform.invoke(null, flags, stub.toByteArray()));
        } finally {
            restore(PATH, path);
            restore(VERSION, version);
            restore("os.arch", arch);
        }
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }

    private static byte[] loader(String version, int fieldAccess) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(V1_8, ACC_PUBLIC, LOADER, null, "java/lang/Object", null);
        writer.visitField(ACC_STATIC | ACC_FINAL, "version", "Ljava/lang/String;", null, version).visitEnd();
        writer.visitField(fieldAccess, "isLoaded", "Ljava/util/concurrent/atomic/AtomicBoolean;", null, null).visitEnd();
        MethodVisitor load = writer.visitMethod(ACC_PUBLIC | ACC_STATIC, "load", "()V", null, null);
        load.visitCode();
        load.visitInsn(RETURN);
        load.visitMaxs(0, 0);
        load.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void assertLoadInstructions(byte[] patched, boolean legacy, String... paths) {
        assertNotNull(patched);
        List<String> instructions = new ArrayList<>();
        new ClassReader(patched).accept(new ClassVisitor(ASM9) {
            @Override public MethodVisitor visitMethod(int access, String name, String desc,
                                                       String signature, String[] exceptions) {
                if (!"load".equals(name) || !"()V".equals(desc)) return null;
                assertTrue((access & ACC_SYNCHRONIZED) != 0);
                return new MethodVisitor(ASM9) {
                    private Label done;

                    @Override public void visitFieldInsn(int opcode, String owner, String field, String desc) {
                        if (opcode == GETSTATIC && LOADER.equals(owner)) instructions.add(field);
                    }

                    @Override public void visitJumpInsn(int opcode, Label target) {
                        if (opcode == IFNE) {
                            done = target;
                            instructions.add("if loaded");
                        }
                    }

                    @Override public void visitLabel(Label label) {
                        if (label == done) instructions.add("done");
                    }

                    @Override public void visitInsn(int opcode) {
                        if (opcode == ICONST_1) instructions.add("true");
                        if (opcode == POP) instructions.add("pop");
                        if (opcode == RETURN) instructions.add("return");
                    }

                    @Override public void visitLdcInsn(Object value) {
                        if (Arrays.asList(paths).contains(value)) instructions.add((String) value);
                    }

                    @Override public void visitIntInsn(int opcode, int operand) {
                        if (opcode == BIPUSH) instructions.add(Integer.toString(operand));
                    }

                    @Override public void visitMethodInsn(int opcode, String owner, String method,
                                                          String descriptor, boolean itf) {
                        if (opcode == INVOKESTATIC) instructions.add(owner + "." + method + descriptor);
                        if (opcode == INVOKEVIRTUAL && "java/util/concurrent/atomic/AtomicBoolean".equals(owner)) {
                            instructions.add(method + descriptor);
                        }
                    }
                };
            }
        }, 0);
        List<String> expected = new ArrayList<>(Arrays.asList("isLoaded", "get()Z", "if loaded"));
        for (String path : paths) {
            expected.add(path);
            expected.add("java/lang/System.load(Ljava/lang/String;)V");
        }
        if (!legacy) {
            expected.add("8");
            expected.add("physx/PlatformChecks.setPlatformBit(I)V");
        }
        expected.addAll(Arrays.asList("isLoaded", "true", "set(Z)V"));
        if (legacy) {
            expected.add("physx/JniThreadManager.init()Z");
            expected.add("pop");
        }
        expected.addAll(Arrays.asList("done", "return"));
        assertEquals(expected, instructions);
    }
}
