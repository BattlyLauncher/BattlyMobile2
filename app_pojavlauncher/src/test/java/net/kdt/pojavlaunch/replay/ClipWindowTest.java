package net.kdt.pojavlaunch.replay;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.util.List;
import static org.junit.Assert.*;

public class ClipWindowTest {
    @Test public void onlyClientShutdownExplainsAnEmptySurface() {
        assertTrue(ReplaySession.clientStopped("[18:15:24] [Render thread/INFO]: Stopping!\nJava Exit code: 0"));
        assertTrue(ReplaySession.clientStopped("[01:02:03] [Client thread/INFO] [Minecraft]: Stopping!\r\n"));
        assertFalse(ReplaySession.clientStopped("[Render thread/INFO]: [CHAT] Stopping!"));
        assertFalse(ReplaySession.clientStopped("[Server thread/INFO]: Stopping!"));
        assertFalse(ReplaySession.clientStopped("[Server thread/INFO]: Stopping server"));
    }

    @Test public void slowCopiesBackOffTemporarilyWithoutChangingUserQuality() {
        ReplaySession.CopyBudget budget = new ReplaySession.CopyBudget();
        long frame = 16_666_667L;
        assertEquals(frame, budget.interval(0, frame, 80_000_000L));
        assertEquals(frame, budget.interval(1, frame, 2_000_000L));
        assertEquals(frame, budget.interval(2, frame, 14_000_000L));
        assertEquals(frame, budget.interval(3, frame, 14_000_000L));
        assertEquals(28_000_000L, budget.interval(4, frame, 14_000_000L));
        assertEquals(28_000_000L, budget.interval(5, frame, 2_000_000L));
        assertEquals(frame, budget.interval(2_000_000_005L, frame, 2_000_000L));
    }

    @Test public void pacingFollowsFrameBudgetWithoutUpsampling() {
        assertEquals(60, ReplaySession.captureRate(60, 120));
        assertEquals(60, ReplaySession.captureRate(60, 60));
        assertEquals(24, ReplaySession.captureRate(60, 30));
        assertEquals(15, ReplaySession.captureRate(15, 120));
        assertEquals(24, ReplaySession.captureRate(24, 0));
        assertEquals(30, ReplaySession.captureRate(30, 60));
        assertEquals(16, ReplaySession.captureRate(30, 20));
        assertEquals(8, ReplaySession.captureRate(24, 10));
        assertEquals(5, ReplaySession.captureRate(24, 3));
    }

    @Test public void trimsOnlyToKeyFramesAndSnapshotsStayValid() throws Exception {
        ClipWindow ring = new ClipWindow(15, 1000);
        ring.push(0, false, ByteBuffer.allocate(1));
        assertTrue(ring.snapshot().isEmpty());
        for (int i = 1; i <= 31; i++) ring.push(i * 500000L, i % 2 == 1, ByteBuffer.allocate(5));
        List<ClipWindow.Sample> saved = ring.snapshot();
        assertTrue(ring.ready());
        ring.push(16000000L, false, ByteBuffer.allocate(5));
        assertEquals(500000L, saved.get(0).time);
        assertEquals(1500000L, ring.snapshot().get(0).time);
        assertTrue(ring.snapshot().get(0).key);
    }

    @Test public void rejectsDuplicateAndOutOfOrderFrames() throws Exception {
        ClipWindow ring = new ClipWindow(30, 20);
        ring.push(1000, true, ByteBuffer.allocate(4));
        ring.push(0, true, ByteBuffer.allocate(4));
        ring.push(1000, false, ByteBuffer.allocate(4));
        assertEquals(1, ring.snapshot().size());
        assertFalse(ring.ready());
    }

    @Test public void reusesOnlyUnpinnedSamplesAndPreservesPayloadLengths() throws Exception {
        ClipWindow ring = new ClipWindow(1, 200);
        byte[] source = new byte[100];
        source[4] = 77;
        ring.push(0, true, ByteBuffer.wrap(source, 4, 88));
        List<ClipWindow.Sample> saved = ring.snapshot();
        for (int i = 1; i < 80; i++) {
            ring.push(i * 1100000L, true, ByteBuffer.allocate(i % 2 == 0 ? 88 : 84));
        }
        assertEquals(77, saved.get(0).data[0]);
        assertEquals(88, saved.get(0).length);
        ClipWindow.Sample last = ring.snapshot().get(0);
        assertEquals(84, last.length);
        assertNotSame(saved.get(0).data, last.data);
        assertTrue(last.data.length >= last.length);
    }

    @Test public void byteBudgetAlsoBoundsLargeKeyframes() throws Exception {
        ClipWindow ring = new ClipWindow(30, 9);
        ring.push(0, true, ByteBuffer.allocate(4));
        ring.push(500000, false, ByteBuffer.allocate(4));
        assertTrue(ring.ready());
        ring.push(600000, true, ByteBuffer.allocate(4));
        assertEquals(1, ring.snapshot().size());
        ring.push(700000, true, ByteBuffer.allocate(20));
        assertTrue(ring.snapshot().isEmpty());
    }

    @Test public void pacingDoesNotAccumulateMillisecondRounding() {
        long period = 1_000_000_000L / 60;
        long deadline = 0;
        for (int i = 0; i < 600; i++)
            deadline = ReplaySession.nextDeadline(deadline + 450_000, deadline, period);
        assertEquals(10_000_450_000L, deadline, 1000);
        long late = deadline + 90_000_000;
        assertEquals(late + period, ReplaySession.nextDeadline(late, deadline, period));
    }

    @Test public void durationsFallBackOnAccountChange() {
        assertEquals(0, ReplayController.durationIndex(-1, false));
        assertEquals(1, ReplayController.durationIndex(30, true));
        assertEquals(3, ReplayController.durationIndex(180, false));
        assertEquals(4, ReplayController.durationIndex(120, true));
        assertEquals(5, ReplayController.durationIndex(180, true));
    }

    @Test public void longCaptureSurvivesRolloversAndStoppingDuringExport() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("clip").toFile();
        try (ClipWindow ring = new ClipWindow(180, 240_000_000, dir)) {
            ByteBuffer payload = ByteBuffer.allocate(2048);
            for (int i = 0; i <= 181 * 60; i++) {
                payload.putInt(0, i);
                payload.rewind();
                ring.push(i * 1_000_000L / 60, i % 60 == 0, payload);
            }
            try (ReplayEncoder.Clip clip = new ReplayEncoder.Clip(null, ring.snapshot())) {
                ring.close();
                assertEquals(10801, clip.frames.size());
                if (java.io.File.separatorChar != '\\') assertEquals(0, dir.list().length);
                for (int i = 0; i < clip.frames.size(); i += 110) {
                    ClipWindow.Sample sample = clip.frames.get(i);
                    assertNull(sample.data);
                    sample.segment.read(payload, sample.offset, sample.length);
                    assertEquals(60 + i, payload.getInt(0));
                }
            }
            assertEquals(0, dir.list().length);
        } finally {
            dir.delete();
        }
    }
}
