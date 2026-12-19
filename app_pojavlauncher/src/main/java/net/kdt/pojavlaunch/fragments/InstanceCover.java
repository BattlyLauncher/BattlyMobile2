package net.kdt.pojavlaunch.fragments;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.widget.TooltipCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.request.FutureTarget;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

/** Fragment-scoped draft. Only the manager applies changes without an explicit Save. */
public final class InstanceCover extends ViewModel {
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private File destination;
    private File draft;
    private boolean reset;
    private boolean immediate;

    static File file(Context context, String key) {
        UUID id = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        return new File(context.getFilesDir(), "instance-cover-" + id + ".jpg");
    }

    static void show(Fragment owner, ImageView image, File file) {
        if (file == null) {
            Glide.with(owner).load(R.drawable.bg_battly_custom_02).centerCrop().into(image);
            return;
        }
        Glide.with(owner).asBitmap().load(file).centerCrop()
                .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)
                .error(R.drawable.bg_battly_custom_02).into(image);
    }

    static ActivityResultLauncher<String> picker(Fragment owner) {
        return owner.registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            InstanceCover cover = new ViewModelProvider(owner).get(InstanceCover.class);
            cover.prepare(owner.requireContext().getApplicationContext(), uri);
        });
    }

    static InstanceCover bind(Fragment owner, ActivityResultLauncher<String> picker, View save) {
        InstanceCover cover = new ViewModelProvider(owner).get(InstanceCover.class);
        cover.immediate = save == null;
        View panel = owner.requireView().findViewById(R.id.instance_cover_panel);
        View change = panel.findViewById(R.id.instance_cover_change);
        View restore = panel.findViewById(R.id.instance_cover_reset);
        ImageView image = panel.findViewById(R.id.instance_cover_image);
        TooltipCompat.setTooltipText(restore, restore.getContentDescription());
        change.setOnClickListener(v -> {
            try {
                picker.launch("image/*");
            } catch (ActivityNotFoundException e) {
                error(v.getContext());
            }
        });
        restore.setOnClickListener(v -> {
            cover.discardDraft();
            cover.reset = true;
            cover.changed(v.getContext());
        });
        cover.loading.observe(owner.getViewLifecycleOwner(), busy -> {
            if (save != null) save.setEnabled(!busy);
            panel.setVisibility(cover.destination == null ? View.GONE : View.VISIBLE);
            if (cover.destination == null) return;
            change.setEnabled(!busy);
            panel.findViewById(R.id.instance_cover_progress).setVisibility(busy ? View.VISIBLE : View.GONE);
            if (busy) {
                restore.setVisibility(View.GONE);
                return;
            }
            File source = cover.draft != null ? cover.draft : cover.destination;
            if (cover.reset || !source.isFile()) source = null;
            restore.setVisibility(source == null ? View.GONE : View.VISIBLE);
            show(owner, image, source);
        });
        return cover;
    }

    void select(Context context, String key) {
        File next = key == null ? null : file(context, key);
        if (next != null && next.equals(destination)) return;
        discardDraft();
        destination = next;
        loading.setValue(false);
    }

    private void prepare(Context context, Uri uri) {
        File target = destination;
        if (target == null) return;
        loading.setValue(true);
        PojavApplication.sExecutorService.execute(() -> {
            File prepared = decode(context, uri);
            Tools.runOnUiThread(() -> {
                // A different panel may have been opened while reading a cloud photo.
                if (target != destination) {
                    if (prepared != null) prepared.delete();
                    return;
                }
                if (prepared == null) {
                    error(context);
                    loading.setValue(false);
                    return;
                }
                discardDraft();
                draft = prepared;
                changed(context);
            });
        });
    }

    private static File decode(Context context, Uri uri) {
        FutureTarget<Bitmap> request = null;
        File temp = null;
        try {
            request = Glide.with(context).asBitmap().load(uri).fitCenter()
                    .disallowHardwareConfig().diskCacheStrategy(DiskCacheStrategy.NONE)
                    .skipMemoryCache(true).submit(1600, 1200);
            Bitmap bitmap = request.get();
            temp = File.createTempFile("instance-cover-", ".jpg", context.getCacheDir());
            try (FileOutputStream stream = new FileOutputStream(temp)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)) throw new IOException();
            }
            return temp;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | ExecutionException | RuntimeException e) {
            if (temp != null) temp.delete();
        } finally {
            if (request != null) Glide.with(context).clear(request);
        }
        return null;
    }

    private void changed(Context context) {
        if (immediate && !save(context)) discardDraft();
        loading.setValue(false);
    }

    boolean save(Context context) {
        if (Boolean.TRUE.equals(loading.getValue()) && !immediate) return false;
        // Rename the completed file so a failed import never truncates the previous cover.
        boolean failed = reset ? destination.exists() && !destination.delete()
                : draft != null && !draft.renameTo(destination);
        if (failed) {
            error(context);
            return false;
        }
        draft = null;
        reset = false;
        return true;
    }

    private static void error(Context context) {
        Toast.makeText(context, R.string.instance_cover_error, Toast.LENGTH_SHORT).show();
    }

    private void discardDraft() {
        if (draft != null) draft.delete();
        draft = null;
        reset = false;
    }

    @Override
    protected void onCleared() {
        destination = null;
        discardDraft();
    }
}
