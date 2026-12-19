package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.*;

import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceImport;
import net.kdt.pojavlaunch.modloaders.modpacks.models.SearchFilters;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class RestorePointsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private File game() throws IOException {
        File game = temp.newFolder("game").getCanonicalFile();
        RestorePoints.setEnabled(game, true);
        return game;
    }

    private RestorePoints.Preview latest(File game) throws IOException {
        return RestorePoints.preview(game, RestorePoints.list(game).get(0));
    }

    @Test public void acceptsRelativeLauncherPathButNotParentTraversal() throws Exception {
        File base = game();
        File profile = new File(temp.getRoot(), "./game");
        RestorePoints.capture(profile, Collections.singletonList(new File(profile, "mods/new.jar")), "change");
        assertEquals(1, RestorePoints.list(base).size());
        assertThrows(IOException.class, () -> RestorePoints.capture(profile, Collections.singletonList(
                new File(profile, "../game/mods/other.jar")), "invalid"));
    }

    @Test public void capturesOnlyWithConsentAndRotatesOnlyThisGame() throws Exception {
        File game = temp.newFolder("game").getCanonicalFile();
        File other = temp.newFolder("other");
        List<File> files = Collections.singletonList(new File(game, "options.txt"));
        RestorePoints.capture(game, files, "ignored");
        assertEquals(0, game.list().length);
        RestorePoints.setEnabled(game, true);
        for (int i = 0; i < 17; i++) RestorePoints.capture(game, files, "change " + i);
        RestorePoints.setEnabled(game, false);
        RestorePoints.capture(game, files, "paused");
        List<RestorePoints.Point> points = RestorePoints.list(game);
        assertEquals(15, points.size());
        assertEquals("change 16", points.get(0).label);
        assertEquals("change 2", points.get(14).label);
        assertTrue(RestorePoints.list(other).isEmpty());
        assertThrows(IOException.class, () -> RestorePoints.preview(other, points.get(0)));
    }

    @Test public void reversesRenameAndEmptyFileAndCanRedo() throws Exception {
        File game = game();
        File active = temp.newFile("game/mods.jar");
        File old = new File(temp.newFolder("game", "mods"), "example.jar");
        File disabled = new File(old.getParentFile(), "example.disabledmod");
        File options = temp.newFile("game/options.txt");
        Files.write(old.toPath(), new byte[]{42});
        RestorePoints.capture(game, Arrays.asList(old, disabled, options, old), "toggle");
        Files.move(old.toPath(), disabled.toPath());
        Files.write(options.toPath(), new byte[]{7});
        RestorePoints.Preview plan = latest(game);
        assertEquals(Collections.singletonList("mods/example.disabledmod"), plan.remove);
        RestorePoints.restore(game, plan, "undo");
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(old.toPath()));
        assertFalse(disabled.exists());
        assertTrue(options.isFile());
        assertEquals(0, options.length());
        RestorePoints.restore(game, latest(game), "redo");
        assertFalse(old.exists());
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(disabled.toPath()));
        assertArrayEquals(new byte[]{7}, Files.readAllBytes(options.toPath()));
        assertTrue(active.exists());
    }

    @Test public void changedAfterPreviewCannotBeRemoved() throws Exception {
        File game = game();
        File file = new File(temp.newFolder("game", "resourcepacks"), "a.zip");
        RestorePoints.capture(game, Collections.singletonList(file), "install");
        Files.write(file.toPath(), new byte[]{1});
        RestorePoints.Preview plan = latest(game);
        Files.write(file.toPath(), new byte[]{2});
        assertThrows(IOException.class, () -> RestorePoints.restore(game, plan, "undo"));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(file.toPath()));
    }

    @Test public void rejectsWorldsCredentialsTraversalAndOversizeBeforePublishing() throws Exception {
        File game = game();
        for (String path : new String[]{"saves/x/level.dat", "saves/x/datapacks/p.zip", "accounts.json",
                "config/tokens.json", "config/auth.json", "mods/../other.jar", "mods", ".battly/profile.json"}) {
            assertThrows(IOException.class, () -> RestorePoints.capture(game,
                    Collections.singletonList(new File(game, path)), "no"));
        }
        File sensitive = new File(temp.newFolder("game", "config"), "settings.json");
        Files.write(sensitive.toPath(), "{\"accessToken\":\"example\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> RestorePoints.capture(game, Collections.singletonList(sensitive), "no"));
        List<File> tooMany = new ArrayList<>();
        for (int i = 0; i <= RestorePoints.MAX_FILES; i++) tooMany.add(new File(game, "mods/" + i + ".jar"));
        assertThrows(IOException.class, () -> RestorePoints.capture(game, tooMany, "large"));
        File large = temp.newFile("game/options.txt");
        try (RandomAccessFile file = new RandomAccessFile(large, "rw")) {
            file.setLength(RestorePoints.POINT_MIB * 1024L * 1024 + 1);
        }
        assertThrows(IOException.class, () -> RestorePoints.capture(game, Collections.singletonList(large), "large"));
        assertTrue(RestorePoints.list(game).isEmpty());
    }

    @Test public void corruptPayloadCannotOverwriteConfiguration() throws Exception {
        File game = game();
        File config = new File(temp.newFolder("game", "config"), "iris.properties");
        Files.write(config.toPath(), new byte[]{1});
        RestorePoints.capture(game, Collections.singletonList(config), "settings");
        Files.write(config.toPath(), new byte[]{2});
        RestorePoints.Preview plan = latest(game);
        File dir = new File(game, ".battly-restore").listFiles()[0];
        File archive = dir.listFiles(f -> f.getName().endsWith(".brp"))[0];
        try (RandomAccessFile file = new RandomAccessFile(archive, "rw")) {
            file.seek(file.length() - 1);
            file.write(3);
        }
        assertThrows(IOException.class, () -> RestorePoints.restore(game, plan, "undo"));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(config.toPath()));
        assertEquals(1, config.getParentFile().list().length);
    }

    @Test public void workspaceCapturesOnlyAfterValidationAndApproval() throws Exception {
        File game = game();
        File dest = new File(temp.newFolder("game", "shaderpacks"), "a.zip");
        Files.write(dest.toPath(), new byte[]{42});
        WorkspaceImport.Item item = new WorkspaceImport(game, SearchFilters.TYPE_SHADER).plan("a.zip");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("shaders/example.fsh"));
            zip.write(1);
        }
        assertThrows(IOException.class, () -> item.install(new ByteArrayInputStream(bytes.toByteArray()), false));
        assertThrows(IOException.class, () -> item.install(new ByteArrayInputStream(new byte[0]), true));
        assertTrue(RestorePoints.list(game).isEmpty());
        item.install(new ByteArrayInputStream(bytes.toByteArray()), true);
        assertEquals(1, RestorePoints.list(game).size());
        RestorePoints.restore(game, latest(game), "undo");
        assertArrayEquals(new byte[]{42}, Files.readAllBytes(dest.toPath()));
    }
}
