package net.kdt.pojavlaunch.battlyworlds;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import org.junit.Test;

import java.io.File;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class WorldsSharingDeviceTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void sameNameAccountsRemainDistinctAcrossLinkAndRemoval() throws Exception {
        String previous = PojavProfile.getCurrentProfileName(context);
        String name = "Link" + Long.toHexString(System.nanoTime() & 0xFFFFFFFFL);
        MinecraftAccount ms = MinecraftAccount.forLogin(name, true);
        ms.username = name;
        ms.isMicrosoft = true;
        ms.profileId = UUID.randomUUID().toString();
        ms.accessToken = "fixture-microsoft-session-not-for-battly";
        ms.save();
        MinecraftAccount battly = MinecraftAccount.forLogin(name, false);
        battly.username = name;
        battly.profileId = UUID.randomUUID().toString();
        battly.accessToken = "fixture-for-the-battly-service-account";
        try {
            battly.save();
            assertNotEquals(ms.storageKey(), battly.storageKey());
            PojavProfile.setCurrentProfile(context, ms.storageKey());
            assertEquals("", BattlyPlusManager.getToken(context));
            assertTrue(PojavProfile.linkBattly(context, ms, battly));
            assertEquals(ms.accessToken, PojavProfile.getCurrentProfileContent(context, null).accessToken);
            assertEquals(battly.accessToken, BattlyWorldsInvites.getBattlyToken(context));
            assertEquals(battly.accessToken, BattlyPlusManager.getToken(context));
            assertTrue(PojavProfile.linkBattly(context, ms, null));
            assertNull(PojavProfile.serviceProfile(context));
            assertTrue(PojavProfile.linkBattly(context, ms, battly));
            PojavProfile.unlinkRemovedProfile(context, battly.storageKey());
            assertEquals("", BattlyWorldsInvites.getBattlyToken(context));
        } finally {
            PojavProfile.unlinkRemovedProfile(context, ms.storageKey());
            PojavProfile.setCurrentProfile(context, previous);
            new File(Tools.DIR_ACCOUNT_NEW, ms.storageKey() + ".json").delete();
            new File(Tools.DIR_ACCOUNT_NEW, battly.storageKey() + ".json").delete();
        }
    }

    @Test public void realCatalogDownloadsRoundTrip() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveWorlds")));
        String id = UUID.randomUUID().toString();
        String json = "{sharedContent:{version:1,id:'" + id + "',files:["
                + "{kind:'mod',name:'sodium-fabric-0.5.13+mc1.20.1.jar',size:971552,provider:'modrinth',"
                + "url:'https://cdn.modrinth.com/data/AANobbMI/versions/OihdIimA/sodium-fabric-0.5.13%2Bmc1.20.1.jar',"
                + "sha256:'688c26029ce69f0b1f7cf936866656ca6723228ac46c4aef5b5f793b1e6abd22',"
                + "digest:'81c64f9c2d3402dfa43ee54d8f5a054f5243bfb08984e3addcab9fe885073c79c43c1c8c41e8f30b625d26a656f82a8e5f370bbbbf222ff1c08f4b324edb7ea4'},"
                + "{kind:'pack',name:'Faithful 32x - 1.20.1.zip',size:11088963,enabled:true,provider:'modrinth',"
                + "url:'https://cdn.modrinth.com/data/w0TnApzs/versions/VgTWEXF2/Faithful%2032x%20-%201.20.1.zip',"
                + "sha256:'1d97e2e2d2a13e883fec748893055b2ae14bed20d0f704f9282270805c44e412',"
                + "digest:'924fa489a4e5877541e28bd51ef1839fca887e7deab5857ca3d6c18dd831b684918556b28072516f29f22039374043e6de4eefa697bc3979d3c568d090fd5862'}]}}";
        assertCatalogRoundTrip(json);
    }

    @Test public void curseForgeDownloadsRoundTrip() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveWorlds")));
        String json = "{sharedContent:{version:1,id:'" + UUID.randomUUID() + "',files:["
                + "{kind:'mod',name:'Searchables-fabric-1.20.1-1.0.3.jar',size:80283,"
                + "provider:'curseforge',url:'https://edge.forgecdn.net/files/5284/14/Searchables-fabric-1.20.1-1.0.3.jar',"
                + "sha256:'d377ecc4e4217705d162164ea8834f71f8f91881016edb941f6d455f77adde09',"
                + "digest:'3fe28bfd8de8f13adeefb4dd5c9a8f97b233a0a1'},"
                + "{kind:'pack',name:'cozy-gui-first-light-2.2.0+1.20.1.zip',size:101365,"
                + "provider:'curseforge',enabled:true,url:'https://edge.forgecdn.net/files/9320/455/cozy-gui-first-light-2.2.0%2b1.20.1.zip',"
                + "sha256:'91aca1d9159966fd27f1811f58281d4836bef21a16d936070709429cc8bab204',"
                + "digest:'0875f23e297378548c68cb3a3a689bf88c2e1980'}]}}";
        WorldsContent.Inventory scanned = assertCatalogRoundTrip(json);
        assertEquals(1490916762L, scanned.files.getJSONObject(0).getLong("fingerprint"));
        assertEquals(3127129535L, scanned.files.getJSONObject(1).getLong("fingerprint"));
    }

    private WorldsContent.Inventory assertCatalogRoundTrip(String json) throws Exception {
        WorldsContent content = WorldsContent.parse(JsonParser.parseString(json).getAsJsonObject());
        File base = new File(context.getCacheDir(), "catalog-test-" + content.id);
        File root = BattlyWorldsGuestProfile.sharedDirectory(base, content.id);
        try {
            content.install(root, (index, name) -> {});
            content.verifyInstalled(root);
            content.install(root, (index, name) -> fail("Re-downloaded a verified file"));
            WorldsContent.Inventory scanned = WorldsContent.scan(root);
            assertEquals(2, scanned.files.length());
            assertTrue(scanned.files.getJSONObject(1).getBoolean("enabled"));
            for (int i = 0; i < 2; i++) {
                assertEquals(content.files.get(i).sha256, scanned.files.getJSONObject(i).getString("sha256"));
            }
            File other = BattlyWorldsGuestProfile.sharedDirectory(base, UUID.randomUUID().toString());
            WorldsContent.cleanExpiredDownloads(other, System.currentTimeMillis() + 2 * 86400000L);
            assertFalse(content.files.get(0).target(root).exists());
            assertTrue(new File(root, "options.txt").exists());
            return scanned;
        } finally {
            for (WorldsContent.Artifact item : content.files) item.target(root).delete();
            new File(root, ".worlds-downloads").delete();
            new File(root, "options.txt").delete();
            new File(root, "mods").delete();
            new File(root, "resourcepacks").delete();
            root.delete();
            root.getParentFile().delete();
            base.delete();
        }
    }
}
