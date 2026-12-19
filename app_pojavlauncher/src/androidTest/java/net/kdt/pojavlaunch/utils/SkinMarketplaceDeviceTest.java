package net.kdt.pojavlaunch.utils;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class SkinMarketplaceDeviceTest {
    @Test public void searchKeepsFiltersAndQuerySeparate() {
        Uri url = Uri.parse(SkinMarketplace.query("  test & blue  ", 2, 1, 0));
        assertEquals("test & blue", url.getQueryParameter("q"));
        assertEquals("alex", url.getQueryParameter("model"));
        assertEquals("popular", url.getQueryParameter("sortBy"));
        assertEquals("1", url.getQueryParameter("page"));
        Uri defaults = Uri.parse(SkinMarketplace.query(" ", 0, 0, 1200));
        assertNull(defaults.getQueryParameter("q"));
        assertNull(defaults.getQueryParameter("model"));
        assertEquals("1000", defaults.getQueryParameter("page"));
    }

    @Test public void catalogueOnlyDisplaysPublicSkinsWithValidFiles() throws Exception {
        JSONObject item = new JSONObject().put("skinId", "abc-123").put("model", "alex")
                .put("name", " Blue ").put("visibility", "public")
                .put("fileUrl", "https://cdn.battlylauncher.com/skins/abc-123.png");
        JSONArray data = new JSONArray().put(item)
                .put(new JSONObject(item.toString()).put("visibility", "private"))
                .put(new JSONObject(item.toString()).put("skinId", ""))
                .put(new JSONObject(item.toString()).put("fileUrl", "https://example.org/other.png"));
        SkinMarketplace page = new SkinMarketplace(new JSONObject().put("success", true)
                .put("pagination", new JSONObject().put("pages", 4000)).put("data", data));
        assertEquals(1000, page.pages);
        assertEquals(1, page.items.size());
        assertTrue(page.items.get(0).slim);
        assertEquals("Blue", page.items.get(0).name);
    }
}
