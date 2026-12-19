package net.kdt.pojavlaunch.modloaders.modpacks.api;

import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.models.ModrinthIndex.ModrinthIndexFile;
import net.kdt.pojavlaunch.progresskeeper.DownloaderProgressWrapper;
import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.AdaptiveDownloadPolicy;
import net.kdt.pojavlaunch.utils.SafeFilePaths;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class ModDownloader {
    private static final ThreadLocal<byte[]> sThreadLocalBuffer = new ThreadLocal<>();
    private final ThreadPoolExecutor mDownloadPool;
    private final AtomicBoolean mTerminator = new AtomicBoolean(false);
    private final AtomicLong mDownloadSize = new AtomicLong(0);
    private final AtomicLong mNetworkBytes = new AtomicLong();
    private final AtomicLong mKnownSize = new AtomicLong();
    private final AtomicLong mUnknownSizes = new AtomicLong();
    private final Object mExceptionSyncPoint = new Object();
    private final File mDestinationDirectory;
    private final boolean mUseFileCount;
    private IOException mFirstIOException;

    public ModDownloader(File destinationDirectory) {
        this(destinationDirectory, false);
    }

    public ModDownloader(File destinationDirectory, boolean useFileCount) {
        this(destinationDirectory, useFileCount,
                AdaptiveDownloadPolicy.resolveWorkers(LauncherPreferences.PREF_DOWNLOAD_THREAD_COUNT));
    }

    ModDownloader(File destinationDirectory, boolean useFileCount, int workers) {
        this.mDownloadPool = new ThreadPoolExecutor(
                workers, workers, 100, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>());
        this.mDownloadPool.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        this.mDestinationDirectory = destinationDirectory;
        this.mUseFileCount = useFileCount;
    }

    public void submitDownload(int fileSize, String relativePath, @Nullable String downloadHash, String... url) throws IOException {
        submitDownload(fileSize, relativePath, downloadHash, null, url);
    }

    void submitDownload(ModrinthIndexFile file) throws IOException {
        submitDownload(file.fileSize, file.path, file.hashes == null ? null : file.hashes.sha1,
                file.hashes == null ? null : file.hashes.sha512, file.downloads);
    }

    private void submitDownload(int fileSize, String relativePath, String downloadHash, String sha512, String[] url) throws IOException {
        File destination = SafeFilePaths.resolveRelative(mDestinationDirectory, relativePath);
        // Single-content installs pass 1 as a placeholder, not a byte length.
        boolean unknown = !mUseFileCount && fileSize <= 1;
        if (unknown) mUnknownSizes.incrementAndGet();
        else mKnownSize.addAndGet(mUseFileCount ? 1 : fileSize);
        mDownloadPool.execute(new DownloadTask(url, destination, downloadHash, sha512, fileSize, unknown));
    }

    public void submitDownload(FileInfoProvider infoProvider) {
        if(!mUseFileCount) throw new RuntimeException("This method can only be used in a file-counting ModDownloader");
        mKnownSize.incrementAndGet();
        mDownloadPool.execute(new FileInfoQueryTask(infoProvider));
    }

    public void awaitFinish(Tools.DownloaderFeedback feedback) throws IOException {
        DownloaderProgressWrapper batch = !mUseFileCount && feedback instanceof DownloaderProgressWrapper
                ? (DownloaderProgressWrapper) feedback : null;
        try {
            mDownloadPool.shutdown();
            while(!mDownloadPool.awaitTermination(20, TimeUnit.MILLISECONDS) && !mTerminator.get()) {
                long total = mUnknownSizes.get() == 0 ? mKnownSize.get() : -1;
                if (batch != null) {
                    Runnable next = mDownloadPool.getQueue().peek();
                    batch.updateBatch(mDownloadSize.get(), total, mNetworkBytes.get(),
                            mDownloadPool.getQueue().size(), next instanceof DownloadTask
                                    ? ((DownloadTask) next).mDestination.getName() : null, mDestinationDirectory);
                } else {
                    feedback.updateProgress((int) mDownloadSize.get(), (int) total);
                }
            }
            if(mTerminator.get()) {
                mDownloadPool.shutdownNow();
                synchronized (mExceptionSyncPoint) {
                    if(mFirstIOException == null) mExceptionSyncPoint.wait();
                    throw mFirstIOException;
                }
            }
        } catch (InterruptedException e) {
            mDownloadPool.shutdownNow();
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Modpack download interrupted");
        } finally {
            if (batch != null) batch.endBatch();
        }
    }

    private static byte[] getThreadLocalBuffer() {
        byte[] buffer = sThreadLocalBuffer.get();
        if(buffer != null) return buffer;
        buffer = new byte[8192];
        sThreadLocalBuffer.set(buffer);
        return buffer;
    }

    private void downloadFailed(IOException exception) {
        mTerminator.set(true);
        synchronized (mExceptionSyncPoint) {
            if(mFirstIOException == null) {
                mFirstIOException = exception;
                mExceptionSyncPoint.notify();
            }
        }
    }

    class FileInfoQueryTask implements Runnable {
        private final FileInfoProvider mFileInfoProvider;
        public FileInfoQueryTask(FileInfoProvider fileInfoProvider) {
            this.mFileInfoProvider = fileInfoProvider;
        }
        @Override
        public void run() {
            try {
                FileInfo fileInfo = mFileInfoProvider.getFileInfo();
                if(fileInfo == null) return;
                new DownloadTask(new String[]{fileInfo.url},
                        SafeFilePaths.resolveRelative(mDestinationDirectory, fileInfo.relativePath), fileInfo.sha1, null, 0, false).run();
            }catch (IOException e) {
                downloadFailed(e);
            } catch (RuntimeException e) {
                downloadFailed(new IOException("Unable to resolve modpack file", e));
            }
        }
    }

    class DownloadTask implements Runnable, DownloadUtils.ByteProgress {
        private final String[] mDownloadUrls;
        private final File mDestination;
        private final String mSha1;
        private final String mSha512;
        private final long mExpectedSize;
        private long last;
        private boolean unknown;

        public DownloadTask(String[] downloadurls,
                            File downloadDestination, String downloadHash, String sha512, long expectedSize, boolean unknown) {
            this.mSha512 = sha512;
            this.mExpectedSize = expectedSize;
            this.unknown = unknown;
            this.mDownloadUrls = downloadurls;
            this.mDestination = downloadDestination;
            this.mSha1 = downloadHash;
        }

        @Override
        public void run() {
            try {
                ModFileDownload.install(mDestinationDirectory, mDestination, mExpectedSize, mSha1, mSha512,
                        mDownloadUrls, (url, staged, refresh) -> {
                            onBytes(0, -1, 0);
                            DownloadUtils.downloadFileMonitored(url, staged, getThreadLocalBuffer(), this, refresh);
                        });
                if (mUseFileCount) mDownloadSize.incrementAndGet();
                else onBytes(mDestination.length(), mDestination.length(), 0);
            } catch (IOException e) {
                downloadFailed(e);
            } catch (RuntimeException e) {
                downloadFailed(new IOException("Download failed: " + mDestination.getName(), e));
            }
        }

        @Override
        public void onBytes(long curr, long max, int received) {
            if(mUseFileCount) return;
            if (unknown && max > 0) {
                mKnownSize.addAndGet(max);
                mUnknownSizes.decrementAndGet();
                unknown = false;
            }
            mNetworkBytes.addAndGet(received);
            mDownloadSize.addAndGet(curr - last);
            last = curr;
        }
    }

    public static class FileInfo {
        public final String url;
        public final String relativePath;
        public final String sha1;

        public FileInfo(String url, String relativePath, @Nullable String sha1) {
            this.url = url;
            this.relativePath = relativePath;
            this.sha1 = sha1;
        }
    }

    public interface FileInfoProvider {
        FileInfo getFileInfo() throws IOException;
    }
}
