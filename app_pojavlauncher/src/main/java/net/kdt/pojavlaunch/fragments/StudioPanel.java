package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.TextViewCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.battlysocial.BattlySocialApi;
import net.kdt.pojavlaunch.utils.BattlyOfflineMode;
import net.kdt.pojavlaunch.utils.BattlySkinApi;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.views.SkinPortrait;
import net.kdt.pojavlaunch.views.StudioPhoto;
import net.kdt.pojavlaunch.views.StudioPhoto.Shot;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class StudioPanel {
    private static final int[] SCENES = {R.drawable.bg_battly_custom_04, R.drawable.bg_battly_custom_05,
            R.drawable.bg_battly_custom_02, R.drawable.bg_battly_custom_03, R.drawable.background, 0};
    private static final int[][] SIZES = {{1080, 1080}, {1920, 1080}, {1080, 1920}};
    private static final String[] RATIOS = {"1:1", "16:9", "9:16"};
    private static final int[][] EXTRA = {{22, -5, 6, 132, 8}, {-14, 17, 114, 58, 12},
            {32, 9, 24, 8, 92}, {0, 5, 70, 70, 28}, {16, -12, 151, 46, 0}, {-16, 20, 7, 18, 30}};
    private static final int[] EXTRA_NAMES = {R.string.studio_plus_pose_high_five,
            R.string.studio_plus_pose_dance, R.string.studio_plus_pose_selfie,
            R.string.studio_pose_hug, R.string.studio_pose_cheer, R.string.studio_pose_lean};
    private static final int MIN_ZOOM = 70;
    private static final int[] ITEMS = {0, R.drawable.minecraft_sunflower, R.drawable.minecraft_nether_star,
            R.drawable.minecraft_book, R.drawable.minecraft_grass_block};
    private static final int[] ITEM_NAMES = {R.string.studio_plus_none, R.string.studio_plus_flower,
            R.string.studio_plus_star, R.string.studio_plus_book, R.string.studio_plus_grass};
    private static final int[] EXPRESSIONS = {R.string.studio_plus_original, R.string.studio_plus_smile,
            R.string.studio_plus_surprise, R.string.studio_plus_hearts};
    private static final int[] LIGHTS = {R.string.studio_plus_natural, R.string.studio_plus_sunset,
            R.string.studio_plus_moon, R.string.studio_plus_mint};

    private final View root;
    private final StudioPhoto photo;
    private final SkinPortrait source;
    private final LinearLayout formats, scenes;
    private final TextView label, dimensions;
    private final StudioExport export;
    private final int[][] poses;
    private final int[] titles;
    private final LinearLayout people;
    private final LinearLayout shots;
    private final SeekBar zoom, distance;
    private Shot shot = Shot.FREE, soloShot = Shot.FREE;
    private int soloZoom;
    private final TextView duo, item, expression;
    private final View remove;
    private final int[] poseIndex = new int[2], held = new int[2], face = new int[2];
    private int scene, person, light;
    private AlertDialog picker;
    private Future<?> download;
    private int request;
    private boolean closed;
    private boolean ready, exporting;

    StudioPanel(View view, SkinPortrait source, int[][] poses, int[] titles, int pose,
                String username, StudioExport export, Runnable back) {
        this.root = view;
        this.source = source;
        this.poses = Arrays.copyOf(poses, poses.length + EXTRA.length);
        this.titles = Arrays.copyOf(titles, titles.length + EXTRA_NAMES.length);
        System.arraycopy(EXTRA, 0, this.poses, poses.length, EXTRA.length);
        System.arraycopy(EXTRA_NAMES, 0, this.titles, titles.length, EXTRA_NAMES.length);
        this.export = export;
        photo = view.findViewById(R.id.studio_photo);
        ((View) photo.getParent()).setClipToOutline(true);
        formats = view.findViewById(R.id.studio_formats);
        scenes = view.findViewById(R.id.studio_scenes);
        label = view.findViewById(R.id.studio_pose);
        dimensions = view.findViewById(R.id.studio_pixels);
        duo = view.findViewById(R.id.studio_plus_duo);
        remove = view.findViewById(R.id.studio_plus_remove);
        people = view.findViewById(R.id.studio_plus_people);
        shots = view.findViewById(R.id.studio_shots);
        addShot(Shot.FREE, R.string.studio_shot_free);
        addShot(Shot.BUDDIES, R.string.studio_shot_buddies);
        addShot(Shot.HIGH_FIVE, R.string.studio_shot_five);
        addShot(Shot.SELFIE, R.string.studio_plus_pose_selfie);
        zoom = slider(R.id.studio_zoom, R.id.studio_percent, MIN_ZOOM);
        distance = slider(R.id.studio_distance, R.id.studio_distance_percent, 0);
        duo.setOnClickListener(v -> loadFriend(null));
        remove.setOnClickListener(v -> {
            if (download != null) {
                cancelLoad();
            } else {
                photo.clearGuest();
                people.setVisibility(View.GONE);
                selectShot(soloShot);
                zoom.setProgress(soloZoom);
                selectPerson(0);
            }
            actions();
        });
        addPerson(view.getResources().getString(R.string.studio_plus_self), 0);
        addPerson("", 1);
        item = option(R.string.studio_plus_item, ITEM_NAMES);
        expression = option(R.string.studio_plus_expression, EXPRESSIONS);
        option(R.string.studio_plus_light, LIGHTS);
        for (int i = 0; i < RATIOS.length; i++) {
            TextView tab = LauncherUi.label(view.getContext(), RATIOS[i], 14, LauncherUi.MUTED);
            tab.setGravity(Gravity.CENTER);
            final int index = i;
            tab.setOnClickListener(v -> format(index));
            formats.addView(tab, new LinearLayout.LayoutParams(0, -1, 1));
        }
        for (int i = 0; i < SCENES.length; i++) addScene(i);
        CheckBox name = view.findViewById(R.id.studio_name);
        // Never put an email or internal account identifier in a shareable image.
        if (username != null && username.matches("[A-Za-z0-9_]{3,16}")) {
            name.setText(username);
            name.setOnCheckedChangeListener((btn, checked) -> photo.setName(checked ? username : null));
        } else name.setVisibility(View.INVISIBLE);

        view.findViewById(R.id.studio_prev).setOnClickListener(v -> showPose(poseIndex[person] - 1));
        view.findViewById(R.id.studio_next).setOnClickListener(v -> showPose(poseIndex[person] + 1));
        View roll = view.findViewById(R.id.studio_roll);
        roll.setOnClickListener(v -> {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            if (shot != Shot.FREE) selectShot(Shot.FREE);
            showPose(poseIndex[person] + random.nextInt(1, this.poses.length));
            int count = SCENES.length - 1;
            showScene((scene + random.nextInt(1, count)) % count);
        });
        TooltipCompat.setTooltipText(roll, view.getResources().getString(R.string.studio_shuffle));
        view.findViewById(R.id.studio_back).setOnClickListener(v -> back.run());
        view.findViewById(R.id.studio_save).setOnClickListener(v -> output(false));
        view.findViewById(R.id.studio_share).setOnClickListener(v -> output(true));
        format(0);
        showPose(pose);
        selectShot(Shot.FREE);
        showScene(0);
    }

    private void addShot(Shot mode, int title) {
        Context c = root.getContext();
        TextView tab = LauncherUi.label(c, c.getString(title), 13, LauncherUi.MUTED);
        tab.setGravity(Gravity.CENTER);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(tab, 9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        tab.setTag(mode);
        tab.setOnClickListener(v -> selectShot(mode));
        shots.addView(tab, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private void selectShot(Shot mode) {
        boolean paired = people.getVisibility() == View.VISIBLE;
        shot = mode;
        for (int i = 0; i < shots.getChildCount(); i++) {
            TextView tab = (TextView) shots.getChildAt(i);
            boolean duoOnly = tab.getTag() == Shot.BUDDIES || tab.getTag() == Shot.HIGH_FIVE;
            tab.setVisibility(duoOnly && !paired ? View.GONE : View.VISIBLE);
            LauncherUi.mark(tab, tab.getTag() == mode);
        }
        root.findViewById(R.id.studio_pose_row).setVisibility(mode == Shot.FREE ? View.VISIBLE : View.GONE);
        root.findViewById(R.id.studio_distance_row).setVisibility(paired ? View.VISIBLE : View.GONE);
        photo.setShot(mode);
        zoom.setMax((paired ? 140 : 175) - MIN_ZOOM);
        zoom.setProgress(mode.zoom - MIN_ZOOM);
        distance.setProgress(mode.distance);
    }

    private SeekBar slider(int id, int valueId, int minimum) {
        SeekBar bar = root.findViewById(id);
        TextView percent = root.findViewById(valueId);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int value = minimum + progress;
                percent.setText(root.getResources().getString(R.string.studio_percent_label, value));
                if (id == R.id.studio_zoom) photo.setZoom(value / 100f);
                else photo.setDistance(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        return bar;
    }

    private void addPerson(String name, int index) {
        TextView tab = LauncherUi.label(root.getContext(), name, 13, LauncherUi.MUTED);
        tab.setGravity(Gravity.CENTER);
        tab.setOnClickListener(v -> selectPerson(index));
        people.addView(tab, new LinearLayout.LayoutParams(0, -1, index == 0 ? 1 : 2));
    }

    private void selectPerson(int index) {
        person = index;
        for (int i = 0; i < people.getChildCount(); i++)
            LauncherUi.mark((TextView) people.getChildAt(i), i == index);
        label.setText(titles[poseIndex[index]]);
        item.setText(ITEM_NAMES[held[index]]);
        expression.setText(EXPRESSIONS[face[index]]);
    }

    private TextView option(int title, int[] choices) {
        Context c = root.getContext();
        LinearLayout rows = root.findViewById(R.id.studio_plus_options);
        LinearLayout row = new LinearLayout(c);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(c, 44));
        params.topMargin = dp(c, 5);
        rows.addView(row, params);
        row.setBackgroundResource(R.drawable.bui_surface);
        row.setPaddingRelative(dp(c, 9), 0, dp(c, 9), 0);
        TextView caption = LauncherUi.label(c, c.getString(title), 13, LauncherUi.MUTED);
        TextView value = LauncherUi.label(c, c.getString(choices[0]), 13, LauncherUi.MINT);
        value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        value.setCompoundDrawablesRelative(null, null,
                LauncherUi.icon(c, R.drawable.bui_chevron_down, 16, LauncherUi.MINT), null);
        for (TextView text : new TextView[]{caption, value}) {
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(text, 9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            row.addView(text, new LinearLayout.LayoutParams(0, -1, text == caption ? .43f : .57f));
        }
        row.setOnClickListener(v -> {
            if (download != null) return;
            String[] names = new String[choices.length];
            for (int i = 0; i < names.length; i++) names[i] = c.getString(choices[i]);
            int current = choices == ITEM_NAMES ? held[person] : choices == EXPRESSIONS ? face[person] : light;
            picker = Tools.showStyledDialog(Tools.createStyledDialogBuilder(c).setTitle(title)
                    .setSingleChoiceItems(names, current, (dialog, i) -> {
                        if (choices == ITEM_NAMES) {
                            held[person] = i;
                            photo.setItem(person == 1, ITEMS[i]);
                        } else if (choices == EXPRESSIONS) {
                            face[person] = i;
                            photo.setExpression(person == 1, SkinPortrait.Expression.values()[i]);
                        } else {
                            light = i;
                            photo.setLight(StudioPhoto.Light.values()[i]);
                        }
                        value.setText(choices[i]);
                        dialog.dismiss();
                    }));
        });
        return value;
    }

    private void cancelLoad() {
        request++;
        if (download != null) download.cancel(true);
        download = null;
    }

    private void loadFriend(@Nullable String friend) {
        Context app = root.getContext().getApplicationContext();
        if (BattlyOfflineMode.isOffline(app)) {
            Toast.makeText(app, R.string.studio_plus_offline, Toast.LENGTH_SHORT).show();
            return;
        }
        MinecraftAccount account = PojavProfile.serviceProfile(app);
        if (account == null || !account.isBattly()) {
            Toast.makeText(app, R.string.studio_plus_login, Toast.LENGTH_SHORT).show();
            return;
        }
        String owner = account.username;
        int ticket = ++request;
        download = PojavApplication.sExecutorService.submit(() -> {
            try {
                if (friend == null) {
                    BattlySocialApi.Overview overview = BattlySocialApi.fetchOverview(app);
                    if (!overview.username.equalsIgnoreCase(owner)) {
                        finishLoad(ticket, () -> message(R.string.studio_plus_login));
                        return;
                    }
                    ArrayList<String> names = new ArrayList<>();
                    for (BattlySocialApi.Friend entry : overview.friends) {
                        if (!entry.username.trim().isEmpty()) names.add(entry.username);
                    }
                    names.sort(String.CASE_INSENSITIVE_ORDER);
                    finishLoad(ticket, () -> chooseFriend(names.toArray(new String[0])));
                } else {
                    Bitmap skin = decodeSkin(BattlySkinApi.downloadCurrentSkinBytes(friend));
                    finishLoad(ticket, () -> showFriend(friend, skin));
                }
            } catch (IOException | org.json.JSONException | RuntimeException e) {
                finishLoad(ticket, () -> message(friend == null ? R.string.studio_plus_friends_failed
                        : R.string.studio_plus_skin_failed));
            }
        });
        actions();
    }

    private void finishLoad(int ticket, Runnable result) {
        Tools.runOnUiThread(() -> {
            if (closed || ticket != request) return;
            download = null;
            if (root.isAttachedToWindow()) result.run();
            actions();
        });
    }

    private void message(int text) {
        Toast.makeText(root.getContext(), text, Toast.LENGTH_SHORT).show();
    }

    private void chooseFriend(String[] names) {
        if (names.length == 0) {
            message(R.string.studio_plus_empty);
            return;
        }
        picker = Tools.showStyledDialog(Tools.createStyledDialogBuilder(root.getContext())
                .setTitle(R.string.studio_plus_choose)
                .setItems(names, (dialog, i) -> loadFriend(names[i]))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void showFriend(String friend, Bitmap skin) {
        int unit = skin.getWidth() / 64;
        boolean thin = Color.alpha(skin.getPixel(54 * unit, 20 * unit)) == 0
                && Color.alpha(skin.getPixel(55 * unit, 31 * unit)) == 0;
        boolean firstGuest = people.getVisibility() != View.VISIBLE;
        if (firstGuest) {
            soloShot = shot;
            soloZoom = zoom.getProgress();
            poseIndex[1] = 0;
            held[1] = face[1] = 0;
        }
        photo.setGuest(skin, thin, poses[poseIndex[1]]);
        photo.setItem(true, ITEMS[held[1]]);
        photo.setExpression(true, SkinPortrait.Expression.values()[face[1]]);
        ((TextView) people.getChildAt(1)).setText(friend);
        people.setVisibility(View.VISIBLE);
        if (firstGuest) selectShot(soloShot == Shot.SELFIE ? Shot.SELFIE : Shot.BUDDIES);
        selectPerson(1);
    }

    static Bitmap decodeSkin(byte[] bytes) throws IOException {
        BitmapFactory.Options size = new BitmapFactory.Options();
        size.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, size);
        int w = size.outWidth;
        if (w < 64 || w > 512 || w % 64 != 0 || (size.outHeight != w && size.outHeight != w / 2))
            throw new IOException("Invalid skin dimensions");
        Bitmap skin = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (skin == null) throw new IOException("Invalid skin");
        if (size.outHeight != w) {
            // Legacy atlases have a single sleeve. Mirror each face into the modern left sleeve.
            Bitmap modern = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(modern);
            canvas.drawBitmap(skin, 0, 0, null);
            int s = w / 64;
            canvas.scale(-1, 1, 48 * s, 0);
            for (int[] face : new int[][]{{44,16,56,4}, {48,16,52,4}, {40,20,52,12},
                    {44,20,56,12}, {48,20,60,12}, {52,20,48,12}}) {
                int x = face[0], y = face[1], to = face[2], h = face[3];
                canvas.drawBitmap(skin, new Rect(x*s, y*s, (x+4)*s, (y+h)*s),
                        new Rect(to*s, (y+32)*s, (to+4)*s, (y+32+h)*s), null);
            }
            skin = modern;
        }
        return android.os.Build.VERSION.SDK_INT >= 33 ? skin : Bitmap.createScaledBitmap(skin, 512, 512, false);
    }

    private void format(int index) {
        for (int i = 0; i < formats.getChildCount(); i++)
            LauncherUi.mark((TextView) formats.getChildAt(i), i == index);
        int[] size = SIZES[index];
        photo.setFormat(size[0], size[1]);
        dimensions.setText(root.getResources().getString(R.string.studio_dimensions, size[0], size[1]));
    }

    private void addScene(int index) {
        Context c = root.getContext();
        ImageView tile = new ImageView(c);
        tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.setCropToPadding(true);
        tile.setClipToOutline(true);
        int p = dp(c, 3);
        tile.setPadding(p, p, p, p);
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
        if (index > 0) cell.setMarginStart(dp(c, 4));
        scenes.addView(tile, cell);
        if (SCENES[index] == 0) {
            Bitmap pattern = Bitmap.createBitmap(48, 48, Bitmap.Config.RGB_565);
            Canvas canvas = new Canvas(pattern);
            canvas.drawColor(0xff48515a);
            Paint paint = new Paint();
            paint.setColor(0xff37414a);
            for (int y = 0; y < 48; y += 6)
                for (int x = y % 12; x < 48; x += 12)
                    canvas.drawRect(x, y, x + 6, y + 6, paint);
            tile.setImageBitmap(pattern);
            tile.setContentDescription(c.getString(R.string.studio_clear));
        } else {
            tile.setContentDescription(c.getString(R.string.battly_background_custom, index + 1));
            Glide.with(root).load(SCENES[index]).override(160, 160).centerCrop().into(tile);
        }
        TooltipCompat.setTooltipText(tile, tile.getContentDescription());
        tile.setOnClickListener(v -> showScene(index));
    }

    private final CustomTarget<Bitmap> target = new CustomTarget<Bitmap>() {
        @Override public void onResourceReady(@NonNull Bitmap result, @Nullable Transition<? super Bitmap> transition) {
            photo.setScene(result);
            ready = true;
            actions();
        }
        @Override public void onLoadCleared(@Nullable Drawable placeholder) {
            photo.setScene(null);
            ready = false;
            actions();
        }
        @Override public void onLoadFailed(@Nullable Drawable error) {
            root.findViewById(R.id.studio_progress).setVisibility(View.GONE);
            Toast.makeText(root.getContext(), R.string.studio_failed, Toast.LENGTH_SHORT).show();
        }
    };

    private void showScene(int index) {
        scene = index;
        for (int i = 0; i < scenes.getChildCount(); i++) {
            View v = scenes.getChildAt(i);
            v.setSelected(i == scene);
            v.setBackground(LauncherUi.shape(v.getContext(), i == scene ? LauncherUi.MINT : Color.TRANSPARENT, 0, 7));
        }
        Glide.with(root).clear(target);
        ready = SCENES[index] == 0;
        actions();
        if (!ready) {
            Glide.with(root).asBitmap().load(SCENES[index]).disallowHardwareConfig()
                    .override(1920, 1080).fitCenter().into(target);
        }
    }

    private void showPose(int index) {
        int pose = poseIndex[person] = (index + poses.length) % poses.length;
        label.setText(titles[pose]);
        if (person == 0) photo.setPose(source, poses[pose]);
        else photo.setGuestPose(poses[pose]);
    }

    private void actions() {
        boolean loading = download != null;
        boolean paired = people.getVisibility() == View.VISIBLE;
        duo.setEnabled(!loading && !exporting);
        duo.setText(loading ? R.string.studio_plus_loading : paired ? R.string.studio_plus_change : R.string.studio_plus_duo);
        remove.setVisibility(paired || loading ? View.VISIBLE : View.GONE);
        remove.setContentDescription(root.getResources().getString(
                loading ? android.R.string.cancel : R.string.studio_plus_remove));
        TooltipCompat.setTooltipText(remove, remove.getContentDescription());
        LinearLayout options = root.findViewById(R.id.studio_plus_options);
        options.setAlpha(loading ? .5f : 1f);
        for (int i = 0; i < options.getChildCount(); i++)
            options.getChildAt(i).setEnabled(!loading);
        boolean enabled = ready && !exporting && !loading;
        root.findViewById(R.id.studio_progress).setVisibility(ready && !exporting ? View.GONE : View.VISIBLE);
        for (int id : new int[]{R.id.studio_share, R.id.studio_save}) {
            View button = root.findViewById(id);
            button.setEnabled(enabled);
            button.setAlpha(enabled ? 1f : .45f);
        }
    }

    private void output(boolean share) {
        if (!ready || exporting || download != null) return;
        exporting = true;
        actions();
        export.request(photo, share, () -> {
            exporting = false;
            actions();
        });
    }

    void close() {
        closed = true;
        cancelLoad();
        if (picker != null) picker.dismiss();
        Glide.with(root.getContext().getApplicationContext()).clear(target);
    }
}
