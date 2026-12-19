package net.kdt.pojavlaunch.replay;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.atomic.AtomicInteger;

/** The ring and a concurrent export can share the same unlinked AVC file. */
final class ReplaySegment implements Closeable {
    private static final int LIMIT = 4 * 1024 * 1024;
    private final FileChannel channel;
    private final File deleteOnClose;
    private final AtomicInteger references = new AtomicInteger(1);
    private int size;

    ReplaySegment(File dir) throws IOException {
        File file = File.createTempFile("battly-replay-", ".tmp", dir);
        try {
            channel = new RandomAccessFile(file, "rw").getChannel();
        } catch (IOException e) {
            file.delete();
            throw e;
        }
        // Android keeps the file alive only while open, even if the process is killed.
        // Windows JVM tests cannot unlink an open file. Android must always unlink now.
        deleteOnClose = File.separatorChar == '\\' ? file : null;
        if (deleteOnClose == null && !file.delete()) {
            channel.close();
            throw new IOException("Cannot unlink Replay buffer");
        }
    }

    boolean fits(int length) {
        return size + length <= LIMIT;
    }

    int append(ByteBuffer input) throws IOException {
        int position = size;
        while (input.hasRemaining()) {
            int n = channel.write(input, size);
            if (n <= 0) throw new IOException("Replay buffer stalled");
            size += n;
        }
        return position;
    }

    void read(ByteBuffer dest, int offset, int length) throws IOException {
        dest.clear();
        dest.limit(length);
        while (dest.hasRemaining()) {
            if (channel.read(dest, offset + dest.position()) <= 0)
                throw new IOException("Incomplete Replay frame");
        }
        dest.flip();
    }

    void retain() {
        references.incrementAndGet();
    }

    @Override public void close() {
        if (references.decrementAndGet() == 0) {
            try {
                channel.close();
            } catch (IOException ignored) { }
            if (deleteOnClose != null) deleteOnClose.delete();
        }
    }
}
