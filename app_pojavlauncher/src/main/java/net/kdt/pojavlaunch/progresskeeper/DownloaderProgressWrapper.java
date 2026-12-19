package net.kdt.pojavlaunch.progresskeeper;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.DownloadUtils;

import java.io.File;

public class DownloaderProgressWrapper implements DownloadUtils.ByteProgress {
    private final int mProgressString;
    private final String mProgressRecord;
    private final TransferProgress.Meter meter = new TransferProgress.Meter();
    private long receivedBytes;
    public String extraString = null;

    public DownloaderProgressWrapper(int progressString, String progressRecord) {
        this.mProgressString = progressString;
        this.mProgressRecord = progressRecord;
    }

    @Override public void onBytes(long current, long total, int received) {
        receivedBytes += received;
        TransferProgress sample = meter.sample(current, total, receivedBytes, 0, null);
        if (sample != null) ProgressKeeper.submitTransfer(mProgressRecord, sample, title(), extraString);
    }

    public void updateBatch(long current, long total, long network, int pending, String next, File destination) {
        TransferProgress sample = meter.sample(current, total, network, pending, next);
        if (sample == null) return;
        ProgressKeeper.reportBatch(this, new ProgressState(mProgressRecord, sample.percent(), title(),
                new Object[]{extraString}, sample, destination));
    }

    public void endBatch() {
        ProgressKeeper.endBatch(this);
    }

    private int title() {
        if (extraString != null) return R.string.download_queue_content;
        return mProgressString == R.string.modpack_download_downloading_metadata
                ? R.string.download_queue_metadata : R.string.download_queue_mods;
    }
}
