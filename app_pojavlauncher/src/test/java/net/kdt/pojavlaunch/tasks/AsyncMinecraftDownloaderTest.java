package net.kdt.pojavlaunch.tasks;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import org.junit.After;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class AsyncMinecraftDownloaderTest {
    @After
    public void clearCatalog() {
        ExtraCore.removeValue(ExtraConstants.RELEASE_TABLE);
    }

    @Test
    public void missingLatestDoesNotTurnTheRequestedVersionIntoNull() {
        JMinecraftVersionList catalog = new JMinecraftVersionList();
        ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, catalog);
        assertEquals(MinecraftProfile.LATEST_RELEASE,
                AsyncMinecraftDownloader.normalizeVersionId(MinecraftProfile.LATEST_RELEASE));
        catalog.latest = Collections.singletonMap("release", "26.4");
        assertEquals("26.4", AsyncMinecraftDownloader.normalizeVersionId(MinecraftProfile.LATEST_RELEASE));
        assertEquals(MinecraftProfile.LATEST_SNAPSHOT,
                AsyncMinecraftDownloader.normalizeVersionId(MinecraftProfile.LATEST_SNAPSHOT));
    }

    @Test
    public void ignoresIncompleteRowsWhenLookingForVersion() {
        JMinecraftVersionList catalog = new JMinecraftVersionList();
        JMinecraftVersionList.Version release = new JMinecraftVersionList.Version();
        release.id = "26.4";
        catalog.versions = new JMinecraftVersionList.Version[]{null, new JMinecraftVersionList.Version(), release};
        ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, catalog);
        assertSame(release, AsyncMinecraftDownloader.getListedVersion("26.4"));
        assertNull(AsyncMinecraftDownloader.getListedVersion("26.5"));
    }
}
