package net.kdt.pojavlaunch.fragments;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.Window;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.HomeSkinLoader;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.views.SkinPortrait;

import java.lang.ref.WeakReference;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class HomePortrait {
    static final String VISIBLE = "showHomeSkin";
    static final String RANDOM = "randomHomePose";
    static final String ANIMATE = "animateHomeSkin";
    private static final String INTERACTIVE = ".interactive";
    private static final int[] NAMES = {R.string.home_pose_classic, R.string.home_pose_wave,
            R.string.home_pose_ready, R.string.home_pose_victory, R.string.home_pose_flight};
    private static final int[] CONTROLS = {R.string.home_pose_turn, R.string.home_pose_head,
            R.string.home_pose_right, R.string.home_pose_left};
    private static final int[] MIN = {-55, -22, 0, 0};
    private static final int[] MAX = {55, 22, 150, 150};
    // Body yaw, head roll, right and left arm elevation, forward reach.
    private static final int[][] DEFAULTS = {
            {-32, -2, 6, 9, 9}, {-22, 8, 9, 146, 6}, {34, -6, 14, 10, 105},
            {-12, 6, 132, 132, 7}, {-28, -12, 82, 105, 18}
    };

    private final View panel;
    private final View scrim;
    private final SkinPortrait portrait;
    private final SharedPreferences preferences;
    private final SharedPreferences accounts;
    private final SharedPreferences.OnSharedPreferenceChangeListener accountChanged = (prefs, key) -> refresh();
    private int generation;
    private int displayedIndex;
    private String accountKey;
    private Editor editor;
    private final StudioExport export;
    private String username;
    private float downX, downY;
    private boolean tracking, dragged;

    HomePortrait(View root, StudioExport export) {
        this.export = export;
        panel = root.findViewById(R.id.home_portrait_panel);
        scrim = root.findViewById(R.id.home_portrait_scrim);
        portrait = root.findViewById(R.id.home_portrait);
        Context context = root.getContext();
        preferences = context.getSharedPreferences("portraitPoses", Context.MODE_PRIVATE);
        accounts = PojavProfile.getPrefs(context);
        accounts.registerOnSharedPreferenceChangeListener(accountChanged);
        panel.setOnClickListener(v -> {
            if (editor == null && accountKey != null) editor = new Editor();
        });
        panel.setOnTouchListener(this::touch);
        int width = context.getResources().getConfiguration().screenWidthDp;
        if (width < 700) {
            ((LinearLayout.LayoutParams) panel.getLayoutParams()).weight =
                    Math.max(.28f, (width - 388) / 344f);
        }
    }

    private boolean interactive() {
        return accountKey != null && preferences.getBoolean(accountKey + INTERACTIVE, false)
                && motionEnabled() && Boolean.TRUE.equals(panel.getRootView().getTag(R.id.bui_motion_enabled));
    }

    private boolean touch(View view, MotionEvent event) {
        float x = event.getX(), y = event.getY();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (!interactive()) return false;
            tracking = true;
            dragged = false;
            downX = x;
            downY = y;
            portrait.react(false);
            return true;
        }
        if (!tracking) return false;
        int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        dragged |= Math.abs(x - downX) > slop || Math.abs(y - downY) > slop;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (dragged && interactive()) {
                    portrait.lookAt((x - portrait.getLeft()) / Math.max(1, portrait.getWidth()),
                            (y - portrait.getTop()) / Math.max(1, portrait.getHeight()));
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                tracking = false;
                if (dragged || event.getActionMasked() != MotionEvent.ACTION_UP)
                    portrait.rest(interactive());
                else view.performClick();
                break;
        }
        return true;
    }

    void refresh() {
        int request = ++generation;
        if (!motionEnabled()) portrait.rest(false);
        MinecraftAccount account = LauncherPreferences.DEFAULT_PREF.getBoolean(VISIBLE, true)
                ? PojavProfile.getCurrentProfileContent(panel.getContext(), null) : null;
        String key = account == null ? null : HomeSkinLoader.key(account);
        if (key == null || !key.equals(accountKey)) {
            tracking = false;
            portrait.rest(false);
            if (editor != null) editor.dialog.dismiss();
            portrait.setSkin(null, false, null);
            panel.setVisibility(View.GONE);
            scrim.setVisibility(View.GONE);
            accountKey = key;
            if (key != null) {
                displayedIndex = LauncherPreferences.DEFAULT_PREF.getBoolean(RANDOM, false)
                        ? java.util.concurrent.ThreadLocalRandom.current().nextInt(DEFAULTS.length)
                        : selected();
            }
        }
        if (account == null) return;
        username = account.username;
        int[] pose = read(displayedIndex);
        WeakReference<HomePortrait> owner = new WeakReference<>(this);
        HomeSkinLoader.load(panel.getContext(), account, (bitmap, slim, rig) -> {
            HomePortrait home = owner.get();
            if (home == null || request != home.generation) return;
            home.portrait.setSkin(bitmap, slim, rig);
            if (home.editor != null) home.editor.preview.copySkin(home.portrait);
            if (home.panel.getVisibility() != View.VISIBLE) {
                home.panel.setVisibility(View.VISIBLE);
                home.scrim.setVisibility(View.VISIBLE);
                if (home.interactive()) {
                    home.portrait.pose(pose, false);
                    home.portrait.react(true);
                } else if (home.motionEnabled()) {
                    int[] entrance = pose.clone();
                    entrance[0] += pose[0] < 0 ? 14 : -14;
                    entrance[1] += pose[1] < 0 ? 9 : -9;
                    entrance[3] = Math.max(0, pose[3] - 48);
                    home.portrait.pose(entrance, false);
                    home.portrait.pose(pose, true);
                } else {
                    home.portrait.pose(pose, false);
                }
            }
        });
    }

    void close() {
        generation++;
        tracking = false;
        portrait.rest(false);
        accounts.unregisterOnSharedPreferenceChangeListener(accountChanged);
        if (editor != null) editor.dialog.dismiss();
    }

    private boolean motionEnabled() {
        return LauncherPreferences.DEFAULT_PREF.getBoolean(ANIMATE, true);
    }

    private int selected() {
        int i = preferences.getInt(accountKey, 0);
        return i >= 0 && i < DEFAULTS.length ? i : 0;
    }

    private int[] read(int index) {
        int[] values = DEFAULTS[index].clone();
        for (int i = 0; i < CONTROLS.length; i++) {
            int value = preferences.getInt(accountKey + "." + index + "." + i, values[i]);
            values[i] = Math.max(MIN[i], Math.min(MAX[i], value));
        }
        return values;
    }

    private final class Editor {
        final Context context = panel.getContext();
        final Dialog dialog = new Dialog(context);
        final SkinPortrait preview;
        final View controls;
        StudioPanel studio;
        final TextView name;
        final SeekBar[] sliders = new SeekBar[CONTROLS.length];
        final CheckBox reactions = new CheckBox(context);
        final int[][] draft = new int[NAMES.length][];
        int index = displayedIndex;

        Editor() {
            for (int i = 0; i < draft.length; i++) draft[i] = read(i);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            controls = dialog.getLayoutInflater().inflate(R.layout.dialog_home_pose, null);
            dialog.setContentView(controls);
            dialog.setOnDismissListener(d -> {
                if (studio != null) studio.close();
                if (editor == this) editor = null;
            });
            dialog.setOnKeyListener((d, key, event) -> {
                if (studio == null || key != android.view.KeyEvent.KEYCODE_BACK) return false;
                if (event.getAction() == android.view.KeyEvent.ACTION_UP) closeStudio();
                return true;
            });
            controls.findViewById(R.id.pose_studio).setOnClickListener(v -> openStudio());
            preview = dialog.findViewById(R.id.pose_preview);
            preview.copySkin(portrait);
            name = dialog.findViewById(R.id.pose_name);
            ImageView scene = dialog.findViewById(R.id.pose_scene);
            Glide.with(panel).load(R.drawable.bg_battly_custom_04).into(scene);
            LinearLayout rows = dialog.findViewById(R.id.pose_sliders);
            for (int i = 0; i < CONTROLS.length; i++) addSlider(rows, i);
            reactions.setText(R.string.studio_plus_reactions);
            reactions.setTextColor(Color.WHITE);
            reactions.setTextSize(13);
            reactions.setButtonTintList(ColorStateList.valueOf(LauncherUi.MINT));
            reactions.setChecked(preferences.getBoolean(accountKey + INTERACTIVE, false));
            reactions.setEnabled(motionEnabled());
            reactions.setAlpha(motionEnabled() ? 1f : .5f);
            reactions.setMinHeight(dp(context, 44));
            rows.addView(reactions, -1, -2);
            bind(false);
            dialog.findViewById(R.id.pose_previous).setOnClickListener(v -> move(-1));
            dialog.findViewById(R.id.pose_next).setOnClickListener(v -> move(1));
            dialog.findViewById(R.id.pose_reset).setOnClickListener(v -> {
                draft[index] = DEFAULTS[index].clone();
                bind(true);
            });
            dialog.findViewById(R.id.pose_cancel).setOnClickListener(v -> dialog.dismiss());
            dialog.findViewById(R.id.pose_save).setOnClickListener(v -> save());
            Window window = dialog.getWindow();
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.getDecorView().setTag(R.id.bui_motion_enabled,
                    panel.getRootView().getTag(R.id.bui_motion_enabled));
            dialog.show();
            if (interactive()) preview.react(false);
            View root = panel.getRootView();
            window.setLayout(Math.min(dp(context, 720), Math.round(root.getWidth() * .94f)),
                    Math.min(dp(context, 344), Math.round(root.getHeight() * .92f)));
        }

        void openStudio() {
            if (studio != null) return;
            View root = dialog.getLayoutInflater().inflate(R.layout.view_studio, null);
            dialog.setContentView(root);
            studio = new StudioPanel(root, preview, draft, NAMES, index, username, export, this::closeStudio);
            LauncherMotion.section(root);
        }

        void closeStudio() {
            studio.close();
            studio = null;
            dialog.setContentView(controls);
            bind(false);
            LauncherMotion.section(controls);
        }

        void move(int delta) {
            index = (index + delta + draft.length) % draft.length;
            bind(true);
        }

        void bind(boolean animate) {
            name.setText(NAMES[index]);
            for (int i = 0; i < sliders.length; i++) sliders[i].setProgress(draft[index][i] - MIN[i]);
            preview.pose(draft[index], animate && motionEnabled());
        }

        void save() {
            SharedPreferences.Editor edit = preferences.edit().putInt(accountKey, index);
            edit.putBoolean(accountKey + INTERACTIVE, reactions.isChecked());
            for (int i = 0; i < draft.length; i++) {
                for (int j = 0; j < CONTROLS.length; j++)
                    edit.putInt(accountKey + "." + i + "." + j, draft[i][j]);
            }
            edit.apply();
            displayedIndex = index;
            portrait.rest(false);
            portrait.pose(draft[index], motionEnabled());
            if (interactive()) portrait.react(true);
            dialog.dismiss();
        }

        void addSlider(LinearLayout rows, int i) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            rows.addView(row, -1, dp(context, 40));
            String title = context.getString(CONTROLS[i]);
            TextView label = LauncherUi.label(context, title, 13, Color.WHITE);
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(label, 9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
            row.addView(label, new LinearLayout.LayoutParams(0, -1, .44f));
            SeekBar slider = sliders[i] = new SeekBar(context);
            slider.setContentDescription(title);
            slider.setMax(MAX[i] - MIN[i]);
            slider.setThumbTintList(ColorStateList.valueOf(LauncherUi.MINT));
            slider.setProgressTintList(ColorStateList.valueOf(LauncherUi.MINT));
            row.addView(slider, new LinearLayout.LayoutParams(0, -1, .56f));
            TextView value = LauncherUi.label(context, "0\u00b0", 12, LauncherUi.MUTED);
            value.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            row.addView(value, dp(context, 38), -1);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                    int angle = progress + MIN[i];
                    value.setText(angle + "\u00b0");
                    if (user) {
                        draft[index][i] = angle;
                        preview.pose(draft[index], false);
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
        }
    }
}
