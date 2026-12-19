package net.kdt.pojavlaunch.modloaders.modpacks.api;

import com.google.gson.JsonObject;
import net.kdt.pojavlaunch.utils.DownloadUtils;
import org.apache.commons.codec.digest.DigestUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ModFileDownloadTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final byte[] good = {1, 2, 3};
    private final String hash = DigestUtils.sha1Hex(good);

    @Test public void brokenLinksAndWrongBytesFallThroughAndStopOnSuccess() throws Exception {
        File target = new File(temp.getRoot(), "mods/mod.jar");
        List<String> tried = new ArrayList<>();
        ModFileDownload.install(temp.getRoot(), target, 3, hash, DigestUtils.sha512Hex(good),
                new String[]{"offline", "corrupt", "working", "unused"}, (url, part, refresh) -> {
                    assertFalse(target.exists());
                    assertEquals(0, part.length());
                    tried.add(url);
                    if ("offline".equals(url)) throw new IOException("404");
                    Files.write(part.toPath(), "working".equals(url) ? good : new byte[3]);
                });
        assertArrayEquals(good, Files.readAllBytes(target.toPath()));
        assertEquals(Arrays.asList("offline", "corrupt", "working"), tried);
        assertEquals(1, target.getParentFile().list().length);
    }

    @Test public void cleanRetryDoesNotResumeFromCorruptBytesOrRedownloadGoodFiles() throws Exception {
        File target = temp.newFile("pixelmon.jar");
        Files.write(target.toPath(), new byte[]{9,9,9});
        List<Boolean> attempts = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ModFileDownload.install(temp.getRoot(), target, 3, hash.toUpperCase(java.util.Locale.ROOT), null,
                    new String[]{"url"}, (url, part, refresh) -> {
                        assertEquals(0, part.length());
                        attempts.add(refresh);
                        Files.write(part.toPath(), refresh ? good : new byte[]{1});
                    });
        }
        assertEquals(Arrays.asList(false,true), attempts);
        assertArrayEquals(good, Files.readAllBytes(target.toPath()));
    }

    @Test public void secondHashMismatchNeverPublishesAndPreservesPreviousFile() throws Exception {
        File target = temp.newFile("old.jar");
        Files.write(target.toPath(), new byte[]{7});
        try {
            ModFileDownload.install(temp.getRoot(), target, 3, hash, DigestUtils.sha512Hex("different"),
                    new String[]{"url"}, (url, part, refresh) -> Files.write(part.toPath(), good));
            fail();
        } catch (DownloadUtils.SHA1VerificationException expected) {
            assertTrue(expected.getMessage().contains("old.jar"));
            assertTrue(expected.getMessage().contains("SHA-512"));
        }
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(target.toPath()));
        assertEquals(1, temp.getRoot().list().length);
    }

    @Test public void noUrlsAndMalformedHashesFailClosed() throws Exception {
        for (String invalid : new String[]{hash, "", "bad"}) {
            try {
                ModFileDownload.install(temp.getRoot(), new File(temp.getRoot(), "mod.jar"),
                        3, invalid, null, new String[0], (url,part,refresh)->fail());
                fail();
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("mod.jar"));
            }
        }
    }

    @Test public void pixelmonLookupRequiresOriginalProjectSizeBothHashesAndOfficialCdn() {
        String project = "59ZceYlU";
        String link = "https://cdn.modrinth.com/data/59ZceYlU/versions/JD18jkjj/Pixelmon-1.21.1-9.4.4-universal.jar";
        String sha1 = "aea6a4d980002e6999081f3be0a0957219ec89fa";
        JsonObject result = new JsonObject();
        result.addProperty("project_id", project);
        JsonObject file = new JsonObject();
        file.addProperty("url", link);
        file.addProperty("size", 401010754);
        JsonObject hashes = new JsonObject();
        hashes.addProperty("sha1", sha1);
        hashes.addProperty("sha512", "expected");
        file.add("hashes", hashes);
        com.google.gson.JsonArray files = new com.google.gson.JsonArray();
        files.add(file);
        result.add("files", files);
        assertEquals(link, ModrinthFileLookup.exactFile(result,project,sha1,"expected",401010754));
        assertNull(ModrinthFileLookup.exactFile(result,project,sha1,"expected",398944199));
        assertNull(ModrinthFileLookup.exactFile(result,project,sha1,"bad",401010754));
        assertNull(ModrinthFileLookup.exactFile(result,project,hash,"expected",401010754));
        assertNull(ModrinthFileLookup.exactFile(result,"other",sha1,"expected",401010754));
        file.addProperty("url", link.replace("cdn.modrinth.com","cdn.modrinth.com@other.example"));
        assertNull(ModrinthFileLookup.exactFile(result,project,sha1,"expected",401010754));
    }
}
