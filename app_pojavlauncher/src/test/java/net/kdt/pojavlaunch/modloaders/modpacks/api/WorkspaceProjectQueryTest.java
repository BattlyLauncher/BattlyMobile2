package net.kdt.pojavlaunch.modloaders.modpacks.api;

import org.junit.Test;

import static net.kdt.pojavlaunch.modloaders.modpacks.models.Constants.*;
import static net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters.*;
import static org.junit.Assert.*;

public class WorkspaceProjectQueryTest {
    @Test public void linksSelectTheCorrectProviderAndType() {
        WorkspaceProjectQuery modrinth = WorkspaceProjectQuery.parse(
                "https://modrinth.com/resourcepack/fresh-animations/version/foo?x=y", SOURCE_CURSEFORGE, TYPE_MOD);
        assertEquals(SOURCE_MODRINTH, modrinth.source);
        assertEquals(TYPE_RESOURCEPACK, modrinth.type);
        assertEquals("fresh-animations", modrinth.id);
        WorkspaceProjectQuery curse = WorkspaceProjectQuery.parse(
                "https://www.curseforge.com/minecraft/modpacks/all-the-mods-10/files", SOURCE_ANY, TYPE_MOD);
        assertTrue(curse.slug);
        assertEquals(TYPE_MODPACK, curse.type);
        assertEquals("all-the-mods-10", curse.id);
    }

    @Test public void providerSelectedIdsAreSafe() {
        assertEquals("238222", WorkspaceProjectQuery.parse("#238222", SOURCE_CURSEFORGE, TYPE_MOD).id);
        assertEquals("AANobbMI", WorkspaceProjectQuery.parse("AANobbMI", SOURCE_MODRINTH, TYPE_MOD).id);
        assertNull(WorkspaceProjectQuery.parse("sodium extra", SOURCE_ANY, TYPE_MOD));
        assertNull(WorkspaceProjectQuery.parse("https://modrinth.com.example/mod/sodium", SOURCE_ANY, TYPE_MOD));
        assertNull(WorkspaceProjectQuery.parse("https://modrinth.com/mod/%2e%2e", SOURCE_ANY, TYPE_MOD));
    }
}
