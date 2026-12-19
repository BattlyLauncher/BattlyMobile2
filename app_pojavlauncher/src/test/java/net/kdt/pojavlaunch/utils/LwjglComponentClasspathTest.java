package net.kdt.pojavlaunch.utils;

import org.junit.Test;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertEquals;

public class LwjglComponentClasspathTest {
    @Test public void eachChannelProvidesItsOwnGlfwBridgeAndCallbackTypes() throws Exception {
        for (String version : Arrays.asList("3.3.3", "3.4.1", "3.4.2", "3.4.3")) {
            File dir = new File("src/main/assets/components/lwjgl3", version);
            URL[] modules = {
                    new File(dir, "lwjgl.jar").toURI().toURL(),
                    new File(dir, "lwjgl-" + version + "-merged-modules.jar").toURI().toURL()
            };
            // Do not let the desktop classpath or another channel supply missing types.
            try (URLClassLoader loader = new URLClassLoader(modules, null)) {
                Class<?> glfw = loader.loadClass("org.lwjgl.glfw.GLFW");
                Class<?> callback = loader.loadClass("org.lwjgl.glfw.GLFWErrorCallback");
                assertEquals(callback, callback.getMethod("createPrint").getReturnType());
                assertEquals(long.class, glfw.getMethod("glfwGetCurrentContext").getReturnType());
                assertEquals(callback, glfw.getMethod("glfwSetErrorCallback",
                        loader.loadClass("org.lwjgl.glfw.GLFWErrorCallbackI")).getReturnType());
                assertEquals(loader.loadClass("org.lwjgl.glfw.GLFWVidMode"),
                        glfw.getMethod("glfwGetVideoMode", long.class).getReturnType());
                loader.loadClass("org.lwjgl.glfw.CallbackBridge");
            } catch (LinkageError | ReflectiveOperationException e) {
                throw new AssertionError("Incomplete GLFW bridge in LWJGL " + version, e);
            }
        }
    }

    @Test public void onlySupplementaryPackagedModulesAreSelected() {
        assertEquals(Arrays.asList("jsr305.jar", "lwjgl-openal.jar", "lwjgl-stb.jar"),
                LwjglComponentClasspath.supplementaryJars(new String[] {
                        "version", "lwjgl.jar", "lwjgl-sdl.jar", "lwjgl-android-natives.jar",
                        "lwjgl-3.3.3-merged-modules.jar", "lwjgl-lwjglx.jar",
                        "lwjgl-lwjglx-2.9.4.jar", "lwjgl-stb.jar", "lwjgl-openal.jar",
                        "jsr305.jar", "lwjgl-stb.jar", "../foreign.jar", "dir/foreign.jar", null }));
    }

    @Test public void missingManifestDoesNotDiscoverExternalFiles() {
        assertEquals(Collections.emptyList(), LwjglComponentClasspath.supplementaryJars(null));
    }
}
