package net.kdt.pojavlaunch.modloaders;

import androidx.test.platform.app.InstrumentationRegistry;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.modloaders.modpacks.api.CommonApi;
import net.kdt.pojavlaunch.modloaders.modpacks.models.Constants;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchResult;
import net.kdt.pojavlaunch.utils.DownloadUtils;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.*;

public class CommunityCatalogDeviceTest {
    @Test public void opensModrinthProjectLinkAndExactId() {
        CommonApi api = new CommonApi(InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getString(R.string.curseforge_api_key));
        SearchFilters filter = new SearchFilters();
        filter.name = "https://modrinth.com/mod/sodium";
        assertExact(api.searchMod(filter, null), "AANobbMI", SearchFilters.TYPE_MOD);
        filter.contentType = SearchFilters.TYPE_MOD;
        filter.source = Constants.SOURCE_MODRINTH;
        filter.name = "#AANobbMI";
        assertExact(api.searchMod(filter, null), "AANobbMI", SearchFilters.TYPE_MOD);
    }

    @Test public void opensCurseForgeProjectLinkAndExactId() {
        String key = InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getString(R.string.curseforge_api_key);
        org.junit.Assume.assumeTrue(!key.trim().isEmpty());
        CommonApi api = new CommonApi(key);
        SearchFilters filter = new SearchFilters();
        filter.name = "https://www.curseforge.com/minecraft/mc-mods/jei";
        assertExact(api.searchMod(filter, null), "238222", SearchFilters.TYPE_MOD);
        filter.contentType = SearchFilters.TYPE_MOD;
        filter.source = Constants.SOURCE_CURSEFORGE;
        filter.name = "#238222";
        assertExact(api.searchMod(filter, null), "238222", SearchFilters.TYPE_MOD);
    }

    @Test public void ornitheCatalogProvidesAnInstallableLegacyProfile() throws Exception {
        FabriclikeUtils ornithe = FabriclikeUtils.ORNITHE_UTILS;
        assertTrue(Arrays.stream(ornithe.downloadGameVersions())
                .anyMatch(v -> "1.8.9".equals(v.version) && v.stable));
        FabricVersion loader = Arrays.stream(ornithe.downloadLoaderVersions("1.8.9"))
                .filter(v -> v.stable).findFirst().orElseThrow(AssertionError::new);
        JSONObject profile = new JSONObject(DownloadUtils.downloadString(
                ornithe.createJsonDownloadUrl("1.8.9", loader.version)));
        assertEquals("1.8.9", profile.getString("inheritsFrom"));
        assertEquals("ornithe-loader-" + loader.version + "-1.8.9", profile.getString("id"));
        assertTrue(profile.getJSONArray("libraries").length() > 0);
    }

    private static void assertExact(SearchResult result, String id, int contentType) {
        assertNotNull(result);
        assertEquals(1, result.totalResultCount);
        assertEquals(id, result.results[0].id);
        assertEquals(contentType, result.results[0].contentType);
    }
}
