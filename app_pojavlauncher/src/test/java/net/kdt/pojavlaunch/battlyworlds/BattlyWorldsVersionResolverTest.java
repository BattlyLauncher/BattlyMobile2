package net.kdt.pojavlaunch.battlyworlds;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertEquals;

public class BattlyWorldsVersionResolverTest {
    @Rule public TemporaryFolder versions = new TemporaryFolder();

    @Test
    public void resolvesEquivalentForgeNamingWithoutDowngradingTheBuild() throws Exception {
        install("forge-1.20.1-47.4.23");
        assertEquals("forge-1.20.1-47.4.23", resolve("1.20.1-forge-47.4.23"));
        assertEquals("1.20.1-forge-47.4.24", resolve("1.20.1-forge-47.4.24"));
    }

    @Test
    public void missingLoaderDoesNotFallBackToVanilla() throws Exception {
        install("1.20.1");
        assertEquals("1.20.1-forge-47.4.23", resolve("1.20.1-forge-47.4.23"));
    }

    @Test
    public void exactVanillaAndFabricIdsStayUnchanged() throws Exception {
        install("1.20.1");
        install("fabric-loader-0.18.6-1.20.1");
        assertEquals("1.20.1", resolve("1.20.1"));
        assertEquals("fabric-loader-0.18.6-1.20.1", resolve("fabric-loader-0.18.6-1.20.1"));
    }

    private void install(String id) throws Exception {
        File directory = versions.newFolder(id);
        new File(directory, id + ".json").createNewFile();
    }

    private String resolve(String version) {
        return BattlyWorldsVersionResolver.findInstalledVersionId(versions.getRoot(), version);
    }
}
