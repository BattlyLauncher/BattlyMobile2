package net.kdt.pojavlaunch.fragments;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.views.StudioPhoto;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/** Only completed, user-requested PNGs may leave the studio cache. */
final class StudioExport {
    private static final String PENDING = "studio.pending";
    private final Fragment owner;
    private final ActivityResultLauncher<String> picker;
    private String pending;

    StudioExport(Fragment fragment) {
        owner = fragment;
        picker = fragment.registerForActivityResult(
                new ActivityResultContracts.CreateDocument("image/png"), this::save);
    }

    void restore(Bundle state) {
        if (state != null) pending = state.getString(PENDING);
    }

    void remember(Bundle state) {
        if (pending != null) state.putString(PENDING, pending);
    }

    private static File directory(Context context) {
        return new File(context.getCacheDir(), "studio");
    }

    void request(StudioPhoto photo, boolean share, Runnable finished) {
        Context app = photo.getContext().getApplicationContext();
        Bitmap bitmap;
        try {
            // Snapshot the exact pose before the picker can resize or recreate the launcher.
            bitmap = photo.snapshot();
        } catch (OutOfMemoryError | RuntimeException e) {
            finished.run();
            toast(app, R.string.studio_failed);
            return;
        }
        PojavApplication.sExecutorService.execute(() -> {
            File png;
            try {
                png = write(directory(app), bitmap);
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Tools.runOnUiThread(() -> {
                    finished.run();
                    toast(app, R.string.studio_failed);
                });
                return;
            } finally {
                bitmap.recycle();
            }
            Tools.runOnUiThread(() -> {
                finished.run();
                if (!photo.isAttachedToWindow() || !owner.isResumed() || owner.isStateSaved()) {
                    png.delete();
                    return;
                }
                try {
                    if (share) {
                        Uri uri = FileProvider.getUriForFile(app, app.getPackageName() + ".studio", png);
                        Intent send = new Intent(Intent.ACTION_SEND).setType("image/png")
                                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        send.setClipData(ClipData.newRawUri(null, uri));
                        owner.startActivity(Intent.createChooser(send, null));
                    } else {
                        pending = png.getName();
                        picker.launch("Battly-Studio.png");
                    }
                } catch (RuntimeException e) {
                    pending = null;
                    png.delete();
                    toast(app, R.string.studio_failed);
                }
            });
        });
    }

    static File write(File folder, Bitmap bitmap) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) throw new IOException();
        File[] old = folder.listFiles();
        long cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1);
        if (old != null) for (File file : old) {
            if (file.getName().endsWith(".png") && file.lastModified() < cutoff) file.delete();
        }
        File png = File.createTempFile("Battly-", ".png", folder);
        boolean done = false;
        try {
            try (FileOutputStream stream = new FileOutputStream(png)) {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException();
            }
            done = true;
            return png;
        } finally {
            if (!done) png.delete();
        }
    }

    private void save(Uri destination) {
        Context app = owner.requireContext().getApplicationContext();
        String name = pending;
        pending = null;
        if (name == null || !name.equals(new File(name).getName()) || !name.endsWith(".png")) {
            if (destination != null) toast(app, R.string.studio_failed);
            return;
        }
        File png = new File(directory(app), name);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                if (destination == null) return;
                try (FileInputStream input = new FileInputStream(png);
                     OutputStream out = app.getContentResolver().openOutputStream(destination, "wt")) {
                    if (out == null) throw new IOException();
                    byte[] buffer = new byte[32768];
                    int n;
                    while ((n = input.read(buffer)) != -1) out.write(buffer, 0, n);
                }
                toast(app, R.string.studio_saved);
            } catch (IOException | RuntimeException e) {
                toast(app, R.string.studio_failed);
            } finally {
                png.delete();
            }
        });
    }

    private static void toast(Context app, int text) {
        Tools.runOnUiThread(() -> Toast.makeText(app, text, Toast.LENGTH_SHORT).show());
    }
}
