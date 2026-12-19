package net.kdt.pojavlaunch.modloaders.modpacks;

import net.kdt.pojavlaunch.modloaders.modpacks.api.DependencyPlan;
import net.kdt.pojavlaunch.modloaders.modpacks.api.ModpackApi;
import net.kdt.pojavlaunch.modloaders.modpacks.models.*;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class DependencyPlanTest {
    private final Map<String, ModDetail> catalog = new HashMap<>();
    private final ModpackApi api = (ModpackApi) Proxy.newProxyInstance(ModpackApi.class.getClassLoader(),
            new Class[]{ModpackApi.class}, (proxy, method, args) -> {
                if (method.getName().equals("getModById")) return catalog.get(args[1]);
                if (method.getName().equals("getModDetails")) return args[0];
                throw new AssertionError(method);
            });

    private ModDetail add(String id, ModDependency... dependencies) {
        ModDetail detail = new ModDetail(new ModItem(0, SearchFilters.TYPE_MOD, id, id, "", null),
                new String[]{"forge", "fabric"}, new String[]{"1.20.1", "1.20.1"},
                new String[]{"url1", "url2"}, new String[]{"1.jar", "2.jar"}, new String[2],
                new String[][]{{"forge"}, {"fabric"}}, new ModDependency[][]{null, dependencies});
        catalog.put(id, detail);
        return detail;
    }

    @Test public void keepsOriginalTargetThroughMultiLoaderCycleAndHonorsSelection() {
        ModDependency lib = new ModDependency("lib", "lib", true);
        ModDetail root = add("root", new ModDependency("addon", "addon", false), lib);
        add("addon", lib).versionLoaders[1] = new String[]{"forge","fabric"};
        add("lib", new ModDependency("root", "root", true));
        DependencyPlan plan = new DependencyPlan(api, root, 1, "fabric", "1.20.1");
        assertEquals(2, plan.entries.size());
        assertEquals("lib", plan.entries.get(0).detail.id);
        assertEquals(1, plan.entries.get(0).index);
        assertTrue(plan.entries.get(0).selected);
        assertFalse(plan.entries.get(1).selected);
        plan.select(1, true);
        plan.select(0, false);
        assertFalse(plan.entries.get(0).selected);
        assertTrue(plan.entries.get(1).selected);
    }

    @Test public void unavailableVersionDoesNotInstallFirstFile() {
        ModDetail root = add("root", new ModDependency("lib", "lib", true));
        add("lib");
        DependencyPlan plan = new DependencyPlan(api, root, 1, "neoforge", "1.20.1");
        assertTrue(plan.entries.isEmpty());
        assertEquals("lib", plan.unavailable.get(0));
    }
}
