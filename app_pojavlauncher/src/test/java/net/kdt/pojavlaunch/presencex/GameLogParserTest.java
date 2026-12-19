package net.kdt.pojavlaunch.presencex;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameLogParserTest {
    @Test public void detectsIntegratedServerOnModernMinecraft() {
        GameLogParser.Event event = GameLogParser.parse(
                "[16:43:34] [Server thread/INFO]: Starting integrated minecraft server version 26.3");
        assertNotNull(event);
        assertEquals("playing", event.phase);
        assertEquals("world", event.kind);
        assertNull(event.location);
    }

    @Test public void disconnectDoesNotConfuseAGuestLeavingWithALocalExit() {
        assertNull(GameLogParser.parse("[12:00:00] [Server thread/INFO]: Guest lost connection: Disconnected"));
        GameLogParser.Event event = GameLogParser.parse(
                "[12:00:00] [Render thread/ERROR]: Couldn't connect to server");
        assertNotNull(event);
        assertEquals("menu", event.phase);
    }
    @Test public void standardConnection() {
        GameLogParser.Event e = GameLogParser.parse("[12:00:00] [Render thread/INFO]: Connecting to example.org, 25565");
        assertEquals("server", e.kind);
        assertEquals("example.org:25565", e.location);
    }
    @Test public void burstOfOutputDoesNotLoseSplitConnectionOrExit() {
        GameLogParser.Stream stream = new GameLogParser.Stream();
        java.util.List<GameLogParser.Event> events = new java.util.ArrayList<>();
        stream.accept(new String(new char[22000]), events::add);
        stream.accept("\r\n[12:00:00] [Render thread/INFO]: Connect", events::add);
        stream.accept("ing to example.org, 25565\r\n[12:01:00] [Render thread/WARN]: Lost connection: Test\n", events::add);
        assertEquals(2, events.size());
        assertEquals("server", events.get(0).kind);
        assertEquals("menu", events.get(1).phase);
    }

    @Test public void ipv6AndPhysicalMenuEvents() {
        GameLogParser.Event event = GameLogParser.parse(
                "[12:00:00] [Client thread/INFO]: Connecting to ::1, 25565");
        assertEquals("[::1]:25565", event.location);
        assertTrue(GameLogParser.parse(
                "[12:00:01] [Sound Library Loader/INFO]: Sound engine started").startupOnly);
    }

    @Test public void supportsLoggerNameInForgeOutput() {
        GameLogParser.Event event = GameLogParser.parse(
                "[12:00:00] [Server thread/INFO] [minecraft/IntegratedServer]: Starting integrated minecraft server version 1.20.1");
        assertNotNull(event);
        assertEquals("world", event.kind);
    }
    @Test public void rejectsChatAndInvalidPorts() {
        assertNull(GameLogParser.parse("[12:00:00] [Render thread/INFO]: [CHAT] Connecting to secret, 25565"));
        assertNull(GameLogParser.parse("Connecting to example.org, 25565"));
        assertNull(GameLogParser.parse("[12:00:00] [Render thread/INFO]: Connecting to example.org, 99999"));
        assertNull(GameLogParser.parse(new String(new char[3000])));
    }
    @Test public void dimensionIsNotWorldName() {
        GameLogParser.Event e = GameLogParser.parse("[12:00:00] [Server thread/INFO]: Preparing start region for dimension minecraft:overworld");
        assertEquals("playing", e.phase);
        assertNull(e.location);
    }
    @Test public void disconnectClearsLocation() {
        GameLogParser.Event e = GameLogParser.parse("[12:00:00] [Server thread/INFO]: Stopping server");
        assertEquals("menu", e.phase);
        assertNull(e.kind);
    }
    @Test public void realNamedWorldLine() {
        GameLogParser.Event e = GameLogParser.parse("[12:00:00] [Server thread/INFO]: Preparing level \"My world\"");
        assertEquals("My world", e.location);
        assertEquals("world", e.kind);
    }
}
