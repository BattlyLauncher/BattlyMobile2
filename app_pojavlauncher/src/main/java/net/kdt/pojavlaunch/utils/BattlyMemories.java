package net.kdt.pojavlaunch.utils;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyMemoriesIndex.Shot;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftLauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class BattlyMemories {
    private final Activity activity;
    private final Runnable afterApply;
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private final Dialog gallery;
    private final RecyclerView grid;
    private final TextView message;
    private final DateTimeFormatter day = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM);
    private final DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void show(Activity activity) {
        show(activity, null);
    }

    public static void show(Activity activity, Runnable afterApply) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        new BattlyMemories(activity, afterApply).open();
    }

    private BattlyMemories(Activity activity, Runnable afterApply) {
        this.activity = activity;
        this.afterApply = afterApply;
        gallery = new Dialog(activity, R.style.BattlyDialog);
        grid = new RecyclerView(activity);
        message = LauncherUi.label(activity, activity.getString(R.string.memories_loading), 14, MUTED);
    }

    private void open() {
        LinearLayout root = panel(gallery, activity.getString(R.string.memories_title), false);
        message.setMaxLines(3);
        message.setGravity(Gravity.CENTER);
        root.addView(message, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        grid.setVisibility(View.GONE);
        root.addView(grid, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {}
            @Override public void onViewDetachedFromWindow(View v) { worker.shutdownNow(); }
        });
        display(gallery, root);
        worker.execute(() -> {
            try {
                List<Shot> shots = discover();
                List<Row> rows = new ArrayList<>();
                Shot previous = null;
                for (Shot shot : shots) {
                    if (worker.isShutdown()) return;
                    if (previous == null || !shot.sameGroup(previous)) {
                        rows.add(new Row(null, group(shot)));
                    }
                    rows.add(new Row(shot, group(shot) + " · " + time.format(shot.date)));
                    previous = shot;
                }
                activity.runOnUiThread(() -> bind(rows));
            } catch (RuntimeException e) {
                activity.runOnUiThread(() -> {
                    if (live(gallery)) message.setText(R.string.memories_scan_failed);
                });
            }
        });
    }

    private List<Shot> discover() {
        File vanilla = new File(Tools.DIR_GAME_NEW);
        Map<File, String> instances = new LinkedHashMap<>();
        // Use the loaded profiles. LauncherProfiles.load() may repair and rewrite them.
        synchronized (LauncherProfiles.class) {
            MinecraftLauncherProfiles profiles = LauncherProfiles.mainProfileJson;
            if (profiles != null && profiles.profiles != null) {
                for (MinecraftProfile profile : profiles.profiles.values()) {
                    if (profile == null) continue;
                    File game = Tools.getGameDirPath(profile);
                    String name = profile.name == null ? "" : profile.name.trim();
                    if (name.isEmpty()) name = game.equals(vanilla)
                            ? activity.getString(R.string.memories_default) : game.getName();
                    instances.put(game, instances.containsKey(game)
                            ? activity.getString(R.string.memories_shared) : name);
                }
            }
        }
        if (!instances.containsKey(vanilla)) instances.put(vanilla, activity.getString(R.string.memories_default));
        return BattlyMemoriesIndex.scan(new File(Tools.DIR_GAME_HOME), activity.getFilesDir(), vanilla, instances);
    }

    private String group(Shot shot) {
        return shot.instance + " · " + day.format(shot.date) + (shot.world.isEmpty() ? "" : " · " + shot.world);
    }

    private LinearLayout panel(Dialog dialog, String title, boolean back) {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(LauncherUi.shape(activity, 0xff101b20, 0x24ffffff, 8));
        root.setPadding(dp(12), dp(4), dp(12), dp(12));
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = LauncherUi.label(activity, title, back ? 14 : 18, 0xffffffff);
        heading.setMaxLines(2);
        LauncherUi.title(heading);
        ImageButton close = new ImageButton(activity);
        close.setImageResource(back ? R.drawable.ic_arrow_back_white : R.drawable.ic_close_white);
        close.setContentDescription(activity.getString(back ? R.string.launcher_nav_back : R.string.memories_close));
        close.setBackground(LauncherUi.shape(activity, 0, 0, 6));
        close.setOnClickListener(v -> dialog.dismiss());
        bar.addView(heading, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        bar.addView(close, back ? 0 : 1, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(bar, MATCH_PARENT, WRAP_CONTENT);
        return root;
    }

    private void display(Dialog dialog, LinearLayout root) {
        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            int width = activity.getResources().getConfiguration().screenWidthDp;
            int height = activity.getResources().getConfiguration().screenHeightDp;
            window.setLayout(dp(Math.min(920, width - 24)), dp(Math.min(780, height - 32)));
        }
    }

    private void bind(List<Row> rows) {
        if (!live(gallery)) return;
        if (rows.isEmpty()) {
            message.setText(R.string.memories_empty);
            return;
        }
        message.setVisibility(View.GONE);
        grid.setVisibility(View.VISIBLE);
        int width = activity.getResources().getConfiguration().screenWidthDp;
        int columns = width >= 820 ? 4 : width >= 560 ? 3 : 2;
        GridLayoutManager layout = new GridLayoutManager(activity, columns);
        layout.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) {
                return rows.get(position).shot == null ? columns : 1;
            }
        });
        grid.setLayoutManager(layout);
        grid.setAdapter(new GalleryAdapter(rows));
    }

    private static final class Row {
        final Shot shot;
        final String label;

        Row(Shot shot, String label) {
            this.shot = shot;
            this.label = label;
        }
    }

    private static final class Holder extends RecyclerView.ViewHolder {
        Future<?> task;
        Holder(View view) { super(view); }
    }

    private final class GalleryAdapter extends RecyclerView.Adapter<Holder> {
        private final List<Row> rows;

        GalleryAdapter(List<Row> rows) { this.rows = rows; }

        @Override public int getItemCount() { return rows.size(); }
        @Override public int getItemViewType(int position) { return rows.get(position).shot == null ? 0 : 1; }

        @Override public Holder onCreateViewHolder(ViewGroup parent, int type) {
            if (type == 0) {
                TextView text = LauncherUi.label(activity, "", 13, MINT);
                text.setMaxLines(2);
                text.setPadding(dp(4), dp(10), dp(4), dp(6));
                text.setLayoutParams(new RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
                return new Holder(text);
            }
            ImageView image = new ImageView(activity);
            image.setBackground(LauncherUi.shape(activity, 0xff203038, 0, 6));
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setClipToOutline(true);
            image.setFocusable(true);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(MATCH_PARENT, dp(104));
            params.setMargins(dp(4), dp(4), dp(4), dp(4));
            image.setLayoutParams(params);
            LauncherMotion.press(image);
            return new Holder(image);
        }

        @Override public void onBindViewHolder(Holder holder, int position) {
            Row row = rows.get(position);
            if (row.shot == null) {
                ((TextView) holder.itemView).setText(row.label);
                return;
            }
            if (holder.task != null) holder.task.cancel(true);
            ImageView image = (ImageView) holder.itemView;
            image.setImageDrawable(null);
            image.setTag(row);
            image.setContentDescription(row.label);
            image.setOnClickListener(v -> preview(row));
            if (worker.isShutdown()) return;
            holder.task = worker.submit(() -> {
                Bitmap thumb = decode(row.shot, 512);
                activity.runOnUiThread(() -> {
                    if (!live(gallery) || image.getTag() != row) return;
                    if (thumb != null) image.setImageBitmap(thumb);
                    else image.setImageResource(R.drawable.bui_alert_window);
                });
            });
        }

        @Override public void onViewRecycled(Holder holder) {
            if (holder.task != null) holder.task.cancel(true);
            holder.itemView.setTag(null);
            if (holder.itemView instanceof ImageView) ((ImageView) holder.itemView).setImageDrawable(null);
        }
    }

    private void preview(Row row) {
        if (!live(gallery)) return;
        Dialog dialog = new Dialog(activity, R.style.BattlyDialog);
        LinearLayout root = panel(dialog, row.label, true);
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(row.label);
        root.addView(image, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        TextView apply = LauncherUi.label(activity, activity.getString(R.string.memories_loading), 14, 0xff10221e);
        apply.setGravity(Gravity.CENTER);
        apply.setMaxLines(2);
        apply.setMinHeight(dp(48));
        apply.setBackground(LauncherUi.shape(activity, MINT, 0, 6));
        apply.setEnabled(false);
        root.addView(apply, MATCH_PARENT, WRAP_CONTENT);
        display(dialog, root);
        Future<?> request = worker.submit(() -> {
            Bitmap bitmap = decode(row.shot, 2048);
            activity.runOnUiThread(() -> {
                if (!live(dialog)) return;
                if (bitmap == null) {
                    dialog.dismiss();
                    toast(R.string.memories_failed);
                    return;
                }
                image.setImageBitmap(bitmap);
                apply.setEnabled(true);
                apply.setText(R.string.memories_apply);
                apply.setOnClickListener(v -> {
                    apply.setEnabled(false);
                    if (BattlyPlusManager.isPlus(activity)) save(dialog, bitmap, apply);
                    else BattlyPlusManager.refreshAsync(activity, plus -> {
                        if (!live(dialog)) return;
                        if (plus && BattlyPlusManager.isPlus(activity)) save(dialog, bitmap, apply);
                        else {
                            apply.setEnabled(true);
                            toast(R.string.battly_plus_required);
                        }
                    });
                });
            });
        });
        dialog.setOnDismissListener(d -> request.cancel(true));
    }

    private void save(Dialog dialog, Bitmap bitmap, TextView apply) {
        apply.setText(R.string.memories_saving);
        worker.execute(() -> {
            File copy = null;
            try {
                copy = File.createTempFile("memory-", ".jpg", activity.getCacheDir());
                try (FileOutputStream stream = new FileOutputStream(copy)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) throw new IOException();
                }
                if (!live(dialog)) return;
                if (!BattlyPlusManager.isPlus(activity)) {
                    failed(dialog, apply, R.string.battly_plus_required);
                    return;
                }
                BattlyBackgrounds.saveCustomBackground(activity, Uri.fromFile(copy));
                activity.runOnUiThread(() -> {
                    if (!live(gallery)) return;
                    dialog.dismiss();
                    gallery.dismiss();
                    // Two consecutive memories share a URI. ImageView otherwise keeps the first one.
                    ImageView background = activity.findViewById(R.id.launcher_background);
                    if (background != null) background.setImageDrawable(null);
                    if (activity instanceof LauncherActivity) {
                        ((LauncherActivity) activity).applyLauncherBackground();
                    } else {
                        BattlyBackgrounds.applySelectedBackground(activity, background);
                    }
                    if (afterApply != null) afterApply.run();
                    toast(R.string.battly_background_applied);
                });
            } catch (Exception e) {
                failed(dialog, apply, R.string.battly_background_custom_failed);
            } finally {
                if (copy != null) copy.delete();
            }
        });
    }

    private void failed(Dialog dialog, TextView apply, int error) {
        activity.runOnUiThread(() -> {
            if (!live(dialog)) return;
            apply.setText(R.string.memories_apply);
            apply.setEnabled(true);
            toast(error);
        });
    }

    private static Bitmap decode(Shot shot, int maxSide) {
        try (FileInputStream stream = shot.open()) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(stream, null, options);
            if (options.outWidth <= 0 || options.outHeight <= 0 || !"image/png".equals(options.outMimeType)) return null;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > maxSide) {
                options.inSampleSize *= 2;
            }
            if (Thread.currentThread().isInterrupted()) return null;
            options.inJustDecodeBounds = false;
            stream.getChannel().position(0);
            return BitmapFactory.decodeStream(stream, null, options);
        } catch (IOException | RuntimeException | OutOfMemoryError ignored) {
            return null;
        }
    }

    private boolean live(Dialog dialog) {
        return !worker.isShutdown() && !activity.isFinishing() && !activity.isDestroyed() && dialog.isShowing();
    }

    private void toast(int text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) { return LauncherUi.dp(activity, value); }
}
