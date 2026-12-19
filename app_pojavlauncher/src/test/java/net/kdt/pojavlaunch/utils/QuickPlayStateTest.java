package net.kdt.pojavlaunch.utils;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class QuickPlayStateTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();
    private QuickPlayState state;

    @Before public void setup() throws Exception {
        state = scope("account", "profile", "client");
    }

    private QuickPlayState scope(String account, String profile, String client) throws Exception {
        return new QuickPlayState(tmp.getRoot(), account, profile, tmp.getRoot(), client, "1.21.1");
    }

    private void entry(String type, String id) throws Exception {
        String json = "[{\"type\":\"" + type + "\",\"id\":\"" + id + "\",\"name\":\"Other\"}]";
        Files.write(state.log.toPath(), json.getBytes(StandardCharsets.UTF_8));
    }

    @Test public void requiresOptInAndExplicitDestination() throws Exception {
        entry("multiplayer", "mc.example.org:25566");
        List<String> args = new ArrayList<>();
        assertNull(state.read(true, null));
        state.append(args, null);
        assertTrue(args.isEmpty());
        assertTrue(state.enabled.createNewFile());
        state.append(args, null);
        assertEquals(Arrays.asList("--quickPlayPath", state.log.getAbsolutePath()), args);
        assertNull(state.read(false, null));
        args.clear();
        state.append(args, state.read(true, null));
        assertEquals(Arrays.asList("--quickPlayPath", state.log.getAbsolutePath(),
                "--quickPlayMultiplayer", "mc.example.org:25566"), args);
    }

    @Test public void exactSaveFolderAndVersionEvenOffline() throws Exception {
        assertTrue(state.enabled.createNewFile());
        entry("singleplayer", "New World");
        assertNull(state.read(false, world -> "1.21.1"));
        File world = tmp.newFolder("saves", "New World");
        Files.write(new File(world, "level.dat").toPath(), new byte[] {1});
        assertNull(state.read(true, folder -> "1.21.4"));
        assertNull(state.read(true, folder -> null));
        List<String> args = new ArrayList<>();
        state.append(args, state.read(false, folder -> "1.21.1"));
        assertEquals(Arrays.asList("--quickPlaySingleplayer", "New World"), args.subList(2, 4));
        entry("singleplayer", "../saves/New World");
        assertNull(state.read(true, folder -> "1.21.1"));
    }

    @Test public void noSharedHistoryOrPrompts() throws Exception {
        QuickPlayState.Target target = new QuickPlayState.Target(true, "play.example.org");
        for (QuickPlayState other : Arrays.asList(scope("other", "profile", "client"),
                scope("account", "other", "client"), scope("account", "profile", "other"),
                new QuickPlayState(tmp.getRoot(), "account", "profile", tmp.newFolder(), "client", "1.21.1"))) {
            assertNotEquals(state.enabled, other.enabled);
            assertNotEquals(state.log, other.log);
            assertNotEquals(state.ticket(target), other.ticket(target));
        }
        assertNotEquals(state.ticket(target), state.ticket(new QuickPlayState.Target(false, target.id)));
    }

    @Test public void rejectsRoomsLocalHostsAndMalformedLogs() throws Exception {
        assertTrue(state.enabled.createNewFile());
        for (String id : Arrays.asList("127.0.0.1", "localhost:25565", "10.10.0.1", "192.168.1.1",
                "100.64.0.1", "172.20.1.2", "::1", "mc.example.org:65536", "mc.example.org:0",
                "mc.example.org --demo", "https://mc.example.org", "foo.local")) {
            entry("multiplayer", id);
            assertNull(id, state.read(true, null));
        }
        entry("realms", "123");
        assertNull(state.read(true, null));
        for (String json : Arrays.asList("[", "[]", "{}", "[null]", "[{},{}]")) {
            Files.write(state.log.toPath(), json.getBytes(StandardCharsets.UTF_8));
            assertNull(state.read(true, null));
        }
    }

    @Test public void preservesExistingLaunches() throws Exception {
        assertTrue(state.enabled.createNewFile());
        for (String arg : Arrays.asList("--server", "--port", "--quickPlayRealms", "--demo",
                "--quickPlayPath=x", "--quickPlaySingleplayer", "--quickPlayMultiplayer")) {
            List<String> args = new ArrayList<>(Collections.singletonList(arg));
            state.append(args, new QuickPlayState.Target(false, "World"));
            assertEquals(Collections.singletonList(arg), args);
        }
    }

    @Test public void requiresDeclaredClientSupport() {
        List<Object> args = new ArrayList<>();
        for (String name : Arrays.asList("quickPlaySingleplayer", "quickPlayMultiplayer", "quickPlayPath")) {
            assertFalse(QuickPlayState.supports("1.21.1", args.toArray()));
            args.add(Collections.singletonMap("value", Arrays.asList("--" + name, "$" + "{" + name + "}")));
        }
        assertTrue(QuickPlayState.supports("1.20", args.toArray()));
        assertTrue(QuickPlayState.supports("26.3", args.toArray()));
        assertFalse(QuickPlayState.supports("1.19.4", args.toArray()));
        assertFalse(QuickPlayState.supports("unknown", args.toArray()));
    }
}
