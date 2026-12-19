package net.kdt.pojavlaunch.progresskeeper;

import java.io.File;

public final class ProgressState {
    public final String key;
    public final int progress, resid;
    public final Object[] varArg;
    public final TransferProgress transfer;
    public final File destination;

    ProgressState(String key, int progress, int resid, Object[] varArg, TransferProgress transfer) {
        this(key, progress, resid, varArg, transfer, null);
    }

    ProgressState(String key, int progress, int resid, Object[] varArg, TransferProgress transfer, File destination) {
        this.key = key;
        this.progress = progress;
        this.resid = resid;
        this.varArg = varArg;
        this.transfer = transfer;
        this.destination = destination;
    }
}
