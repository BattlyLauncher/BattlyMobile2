package net.kdt.pojavlaunch.utils;

import static android.content.res.Configuration.ORIENTATION_LANDSCAPE;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.signature.ObjectKey;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Calendar;
import java.util.Locale;

public final class BattlyBackgrounds {
    public static final String PREF_SELECTED_BACKGROUND = "battly_selected_background";
    public static final String PREF_CUSTOM_BACKGROUND_PATH = "battly_custom_background_path";
    public static final String PREF_CUSTOM_BACKGROUND_MIME = "battly_custom_background_mime";
    private static final String PREF_DYNAMIC = "battly_dynamic_home_enabled";
    private static final String PREF_WEATHER = "battly_dynamic_home_weather";
    private static final String PREF_HOLIDAYS = "battly_dynamic_home_holidays";
    private static final String DYNAMIC_KEY = "dynamic_home";
    private static final String PREF_ONBOARDING_PROMPTED = "battly_background_onboarding_prompted";
    private static final String DEFAULT_KEY = "default";
    private static final String ANIMATED_KEY = "animated_plus";
    private static final String CUSTOM_FILE_KEY = "custom_file";

    private static final BackgroundOption[] OPTIONS = new BackgroundOption[] {
            new BackgroundOption(DEFAULT_KEY, R.drawable.background, 0),
            new BackgroundOption("custom_01", R.drawable.bg_battly_custom_01, 1),
            new BackgroundOption("custom_02", R.drawable.bg_battly_custom_02, 2),
            new BackgroundOption("custom_03", R.drawable.bg_battly_custom_03, 3),
            new BackgroundOption("custom_04", R.drawable.bg_battly_custom_04, 4),
            new BackgroundOption("custom_05", R.drawable.bg_battly_custom_05, 5),
            new BackgroundOption("custom_06", R.drawable.bg_battly_custom_06, 6),
            new BackgroundOption("custom_07", R.drawable.bg_battly_custom_07, 7),
            new BackgroundOption("custom_08", R.drawable.bg_battly_custom_08, 8),
            new BackgroundOption(ANIMATED_KEY, R.drawable.bg_battly_custom_06, -1, true, true, false),
            new BackgroundOption(CUSTOM_FILE_KEY, R.drawable.background, -2, true, false, true)
    };

    private static final int[] ANIMATED_RESOURCES = new int[] {
            R.drawable.background,
            R.drawable.bg_battly_custom_01,
            R.drawable.bg_battly_custom_02,
            R.drawable.bg_battly_custom_04,
            R.drawable.bg_battly_custom_06,
            R.drawable.bg_battly_custom_08
    };

    private BattlyBackgrounds() {
    }

    public interface PlusActionHandler {
        void onPickCustomBackground();
    }

    public static void applySelectedBackground(Context context, @Nullable ImageView target) {
        if (target == null) {
            return;
        }
        String selectedKey = getSelectedKey(context);
        if (DYNAMIC_KEY.equals(selectedKey)) {
            SharedPreferences settings = prefs(context);
            DynamicHomeBackground.apply(target, settings.getInt(PREF_WEATHER, DynamicHomeBackground.CLEAR),
                    settings.getBoolean(PREF_HOLIDAYS, false));
            return;
        }
        DynamicHomeBackground.remove(target);
        if (CUSTOM_FILE_KEY.equals(selectedKey) && BattlyPlusManager.isPlus(context)) {
            File customFile = getCustomBackgroundFile(context);
            if (customFile.exists()) {
                if (isCustomVideoSelected(context)) {
                    target.setImageResource(R.drawable.background);
                    return;
                }
                if (isCustomGifSelected(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    try {
                        Drawable drawable = ImageDecoder.decodeDrawable(
                                ImageDecoder.createSource(customFile));
                        target.setImageDrawable(drawable);
                        return;
                    } catch (Throwable ignored) {
                        // Fall through to normal ImageView URI handling.
                    }
                }
                target.setImageURI(Uri.fromFile(customFile));
                return;
            }
        }
        target.setImageResource(getSelectedBackgroundRes(context));
    }

    public static int getSelectedBackgroundRes(Context context) {
        String selectedKey = getSelectedKey(context);
        if (DYNAMIC_KEY.equals(selectedKey)) return DynamicHomeBackground.landscape(Calendar.getInstance());
        for (BackgroundOption option : OPTIONS) {
            if (option.key.equals(selectedKey)) {
                return option.drawableRes;
            }
        }
        return R.drawable.background;
    }

    public static int[] getAnimatedBackgroundResources() {
        return ANIMATED_RESOURCES.clone();
    }

    public static boolean isAnimatedSelected(Context context) {
        return ANIMATED_KEY.equals(getSelectedKey(context)) && BattlyPlusManager.isPlus(context);
    }

    public static boolean isCustomSelected(Context context) {
        return CUSTOM_FILE_KEY.equals(getSelectedKey(context)) && BattlyPlusManager.isPlus(context)
                && getCustomBackgroundFile(context).exists();
    }

    public static boolean isCustomVideoSelected(Context context) {
        return isCustomSelected(context) && getCustomBackgroundMime(context).startsWith("video/");
    }

    public static boolean isCustomGifSelected(Context context) {
        String mime = getCustomBackgroundMime(context);
        return isCustomSelected(context)
                && ("image/gif".equalsIgnoreCase(mime)
                || getCustomBackgroundFile(context).getName().toLowerCase(Locale.ROOT).endsWith(".gif"));
    }

    public static Uri getCustomBackgroundUri(Context context) {
        return Uri.fromFile(getCustomBackgroundFile(context));
    }

    public static void saveCustomBackground(Context context, Uri sourceUri) throws Exception {
        String mime = context.getContentResolver().getType(sourceUri);
        String extension = extensionFor(context, sourceUri, mime);
        if (!Tools.isValidString(mime) || "application/octet-stream".equalsIgnoreCase(mime)) {
            mime = mimeForExtension(extension);
        }
        File parent = getCustomBackgroundDirectory(context);
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create backgrounds folder");
        }
        File target = new File(parent, "custom-background." + extension);
        File previous = getCustomBackgroundFile(context);
        File pending = File.createTempFile("import-", ".tmp", parent);
        try {
            try (InputStream inputStream = context.getContentResolver().openInputStream(sourceUri);
                 FileOutputStream outputStream = new FileOutputStream(pending)) {
                if (inputStream == null) {
                    throw new IllegalArgumentException("Could not open selected background");
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, read);
                }
            }
            if (pending.length() == 0) throw new IllegalArgumentException("Empty background");
            // Both paths share a directory. Only replace the old file once the copy is complete.
            android.system.Os.rename(pending.getAbsolutePath(), target.getAbsolutePath());
        } finally {
            if (pending.exists()) pending.delete();
        }
        prefs(context).edit()
                .putBoolean(PREF_DYNAMIC, false)
                .putString(PREF_SELECTED_BACKGROUND, CUSTOM_FILE_KEY)
                .putString(PREF_CUSTOM_BACKGROUND_PATH, target.getAbsolutePath())
                .putString(PREF_CUSTOM_BACKGROUND_MIME, mime)
                .apply();
        if (!previous.equals(target) && parent.equals(previous.getParentFile())
                && previous.getName().startsWith("custom-background.") && previous.isFile()) {
            previous.delete();
        }
    }

    public static boolean wasOnboardingPromptShown(Context context) {
        return prefs(context).getBoolean(PREF_ONBOARDING_PROMPTED, false);
    }

    public static void markOnboardingPromptShown(Context context) {
        prefs(context).edit().putBoolean(PREF_ONBOARDING_PROMPTED, true).apply();
    }

    public static void showSelector(Context context, @Nullable ImageView livePreview) {
        AlertDialog dialog = new AlertDialog.Builder(context, R.style.BattlyDialog).create();
        ScrollView scrollView = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(context, 18);
        root.setPadding(padding, padding, padding, padding);
        scrollView.addView(root);

        TextView title = new TextView(context);
        title.setText(R.string.battly_background_title);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(20);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText(R.string.battly_background_subtitle);
        subtitle.setTextColor(0xFFC7D4DF);
        subtitle.setTextSize(13);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        subtitleParams.setMargins(0, dp(context, 4), 0, dp(context, 12));
        root.addView(subtitle, subtitleParams);

        GridLayout grid = new GridLayout(context);
        grid.setColumnCount(context.getResources().getConfiguration().orientation == ORIENTATION_LANDSCAPE ? 3 : 2);
        root.addView(grid);

        populateOptions(context, grid, livePreview, dialog::dismiss, true);

        dialog.setView(scrollView);
        dialog.show();
    }

    public static void populateOptions(Context context, GridLayout grid, @Nullable ImageView livePreview,
            @Nullable Runnable afterSelect, boolean showToast) {
        populateOptions(context, grid, livePreview, afterSelect, showToast, null);
    }

    public static void populateOptions(Context context, GridLayout grid, @Nullable ImageView livePreview,
            @Nullable Runnable afterSelect, boolean showToast, @Nullable PlusActionHandler actionHandler) {
        if (grid == null) {
            return;
        }
        grid.removeAllViews();
        int width = context.getResources().getConfiguration().screenWidthDp;
        int columns = width >= 1050 ? 4 : width >= 640 ? 3 : 2;
        grid.setColumnCount(columns);
        if (grid.getId() == R.id.background_settings_grid) {
            addHomeControls(context, grid, columns, livePreview, afterSelect, () -> {
                if (grid.isAttachedToWindow()) {
                    populateOptions(context, grid, livePreview, afterSelect, showToast, actionHandler);
                }
            });
        }
        int firstCard = grid.getChildCount();
        String selectedKey = getSelectedKey(context);
        for (int i = 0; i < OPTIONS.length; i++) {
            BackgroundOption option = OPTIONS[i];
            View card = LayoutInflater.from(context).inflate(R.layout.item_bui_background, grid, false);
            bindOption(context, card, option);
            markOption(card, option.key.equals(selectedKey));
            GridLayout.LayoutParams cardParams = new GridLayout.LayoutParams();
            cardParams.width = 0;
            cardParams.height = dp(context, width >= 820 ? 104 : 90);
            cardParams.columnSpec = GridLayout.spec(i % columns, 1f);
            cardParams.rowSpec = GridLayout.spec(firstCard + i / columns);
            int gap = dp(context, 4);
            cardParams.setMargins(gap, gap, gap, gap);
            grid.addView(card, cardParams);

            card.setOnClickListener(v -> {
                if (option.plusOnly && !BattlyPlusManager.isPlus(context)) {
                    BattlyPlusManager.refreshAsync(context, plus -> {
                        if (!v.isAttachedToWindow()) return;
                        if (!plus) {
                            Toast.makeText(context, R.string.battly_plus_required, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selectOption(context, grid, livePreview, afterSelect, showToast, actionHandler, option);
                    });
                    return;
                }
                selectOption(context, grid, livePreview, afterSelect, showToast, actionHandler, option);
            });
        }
    }

    private static void selectOption(Context context, GridLayout grid, @Nullable ImageView livePreview,
            @Nullable Runnable afterSelect, boolean showToast, @Nullable PlusActionHandler actionHandler,
            BackgroundOption option) {
        if (option.customPicker) {
            if (actionHandler != null) {
                actionHandler.onPickCustomBackground();
            } else {
                Toast.makeText(context, R.string.battly_background_custom_picker_unavailable, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        boolean wasDynamic = prefs(context).getBoolean(PREF_DYNAMIC, false);
        prefs(context).edit().putBoolean(PREF_DYNAMIC, false)
                .putString(PREF_SELECTED_BACKGROUND, option.key).apply();
        applySelectedBackground(context, livePreview);
        if (wasDynamic) {
            populateOptions(context, grid, livePreview, afterSelect, showToast, actionHandler);
        } else {
            markSelection(grid, option.key);
        }
        if (showToast) {
            Toast.makeText(context, R.string.battly_background_applied, Toast.LENGTH_SHORT).show();
        }
        if (afterSelect != null) {
            afterSelect.run();
        }
    }

    private static void addHomeControls(Context context, GridLayout grid, int columns,
            @Nullable ImageView livePreview, @Nullable Runnable afterSelect, Runnable refreshGrid) {
        SharedPreferences settings = prefs(context);
        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.VERTICAL);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(0), GridLayout.spec(0, columns, GridLayout.FILL));
        params.width = 0;
        int gap = dp(context, 4);
        params.setMargins(gap, 0, gap, gap);
        grid.addView(controls, params);

        SwitchCompat enabled = homeSwitch(context, R.string.battly_dynamic_home_title,
                settings.getBoolean(PREF_DYNAMIC, false));
        enabled.setCompoundDrawablesRelative(
                LauncherUi.icon(context, R.drawable.bui_sparkles, 18, LauncherUi.MINT), null, null, null);
        enabled.setCompoundDrawablePadding(dp(context, 9));
        controls.addView(enabled);

        LinearLayout options = new LinearLayout(context);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setVisibility(enabled.isChecked() ? View.VISIBLE : View.GONE);
        controls.addView(options);
        TextView schedule = LauncherUi.label(context, context.getString(R.string.battly_dynamic_home_schedule),
                12, LauncherUi.MUTED);
        schedule.setMaxLines(Integer.MAX_VALUE);
        schedule.setPadding(0, 0, 0, dp(context, 8));
        options.addView(schedule);

        Runnable apply = () -> {
            applySelectedBackground(context, livePreview);
            if (afterSelect != null) afterSelect.run();
        };
        enabled.setOnCheckedChangeListener((button, checked) -> {
            settings.edit().putBoolean(PREF_DYNAMIC, checked).apply();
            options.setVisibility(checked ? View.VISIBLE : View.GONE);
            markSelection(grid, getSelectedKey(context));
            apply.run();
        });

        RadioGroup weather = new RadioGroup(context);
        weather.setOrientation(LinearLayout.HORIZONTAL);
        weather.setBackground(LauncherUi.shape(context, 0x30000000, 0x20ffffff, 6));
        options.addView(weather);
        int[] labels = {R.string.battly_dynamic_home_clear, R.string.battly_dynamic_home_rain,
                R.string.battly_dynamic_home_snow};
        int current = settings.getInt(PREF_WEATHER, DynamicHomeBackground.CLEAR);
        for (int i = 0; i < labels.length; i++) {
            RadioButton item = new RadioButton(context);
            item.setId(View.generateViewId());
            item.setButtonDrawable(null);
            item.setGravity(Gravity.CENTER);
            item.setText(labels[i]);
            item.setTextSize(13);
            item.setMinHeight(dp(context, 48));
            item.setPadding(gap, gap, gap, gap);
            weather.addView(item, new RadioGroup.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
            item.setChecked(i == current);
            LauncherUi.mark(item, item.isChecked());
        }
        weather.setOnCheckedChangeListener((group, checkedId) -> {
            RadioButton checked = group.findViewById(checkedId);
            if (checked == null) return;
            for (int i = 0; i < group.getChildCount(); i++) {
                RadioButton item = (RadioButton) group.getChildAt(i);
                LauncherUi.mark(item, item == checked);
            }
            settings.edit().putInt(PREF_WEATHER, group.indexOfChild(checked)).apply();
            apply.run();
        });

        SwitchCompat holidays = homeSwitch(context, R.string.battly_dynamic_home_holidays,
                settings.getBoolean(PREF_HOLIDAYS, false));
        options.addView(holidays);
        holidays.setOnCheckedChangeListener((button, checked) -> {
            settings.edit().putBoolean(PREF_HOLIDAYS, checked).apply();
            apply.run();
        });

        if (context instanceof Activity) {
            TextView memories = LauncherUi.label(context, context.getString(R.string.memories_title),
                    13, 0xffffffff);
            memories.setCompoundDrawablesRelative(LauncherUi.icon(context, R.drawable.bui_history,
                    18, LauncherUi.MINT), null, LauncherUi.icon(context,
                    R.drawable.bui_chevron_right, 18, LauncherUi.MUTED), null);
            memories.setCompoundDrawablePadding(dp(context, 9));
            memories.setMinHeight(dp(context, 48));
            memories.setBackground(LauncherUi.shape(context, 0, 0, 6));
            memories.setFocusable(true);
            LauncherMotion.press(memories);
            memories.setOnClickListener(v -> BattlyMemories.show((Activity) context, refreshGrid));
            controls.addView(memories);
        }
    }

    private static SwitchCompat homeSwitch(Context context, int label, boolean checked) {
        SwitchCompat toggle = new SwitchCompat(context);
        toggle.setText(label);
        toggle.setTextColor(0xffffffff);
        toggle.setTextSize(13);
        toggle.setGravity(Gravity.CENTER_VERTICAL);
        toggle.setMinHeight(dp(context, 48));
        toggle.setSwitchPadding(dp(context, 8));
        toggle.setBackground(LauncherUi.shape(context, 0, 0, 6));
        toggle.setChecked(checked);
        return toggle;
    }

    private static void markSelection(GridLayout grid, String selectedKey) {
        int firstCard = grid.getChildCount() - OPTIONS.length;
        for (int i = 0; i < OPTIONS.length; i++) {
            markOption(grid.getChildAt(firstCard + i), OPTIONS[i].key.equals(selectedKey));
        }
    }

    private static void bindOption(Context context, View card, BackgroundOption option) {
        LauncherMotion.press(card);
        TextView label = card.findViewById(R.id.bui_wallpaper_label);
        label.setText(getLabel(context, option));
        if (option.plusOnly) {
            card.findViewById(R.id.bui_wallpaper_plus).setVisibility(View.VISIBLE);
            if (!BattlyPlusManager.isPlus(context)) {
                card.setContentDescription(label.getText() + ", " + context.getString(R.string.battly_plus_locked));
            }
        }
        if (option.animated) card.setTag("animated");
        if (option.customPicker) card.setTag("custom");
        ImageView image = card.findViewById(R.id.bui_wallpaper_image);
        File file = option.customPicker ? getCustomBackgroundFile(context) : null;
        if (file != null && file.isFile() && BattlyPlusManager.isPlus(context)) {
            Glide.with(context).asBitmap().load(file).signature(new ObjectKey(file.lastModified()))
                    .centerCrop().error(option.drawableRes).into(image);
        } else {
            Glide.with(context).asBitmap().load(option.drawableRes).centerCrop().into(image);
        }
    }

    private static void markOption(View card, boolean selected) {
        Context context = card.getContext();
        card.setSelected(selected);
        card.setBackground(LauncherUi.shape(context, selected ? LauncherUi.MINT : 0x24ffffff, 0, 8));
        View check = card.findViewById(R.id.bui_wallpaper_check);
        check.setVisibility(selected ? View.VISIBLE : View.GONE);
        if (selected) check.setBackground(LauncherUi.shape(context, LauncherUi.MINT, 0, 11));
        TextView label = card.findViewById(R.id.bui_wallpaper_label);
        label.setTextColor(selected ? LauncherUi.MINT : 0xffffffff);
    }

    private static CharSequence getLabel(Context context, BackgroundOption option) {
        if (option.animated) {
            return context.getString(R.string.battly_background_animated_plus);
        }
        if (option.customPicker) {
            return context.getString(R.string.battly_background_custom_file);
        }
        if (option.number == 0) {
            return context.getString(R.string.battly_background_default);
        }
        return context.getString(R.string.battly_background_custom, option.number);
    }

    private static String getSelectedKey(Context context) {
        // Keep the original selection intact, including a Plus file or slideshow.
        if (prefs(context).getBoolean(PREF_DYNAMIC, false)) return DYNAMIC_KEY;
        String selectedKey = prefs(context).getString(PREF_SELECTED_BACKGROUND, DEFAULT_KEY);
        if ((ANIMATED_KEY.equals(selectedKey) || CUSTOM_FILE_KEY.equals(selectedKey))
                && !BattlyPlusManager.isPlus(context)) {
            return DEFAULT_KEY;
        }
        return selectedKey;
    }

    private static File getCustomBackgroundFile(Context context) {
        String path = prefs(context).getString(PREF_CUSTOM_BACKGROUND_PATH, "");
        if (path != null && !path.trim().isEmpty()) {
            return new File(path);
        }
        return new File(getCustomBackgroundDirectory(context), "custom-background");
    }

    private static File getCustomBackgroundDirectory(Context context) {
        File base = context.getExternalFilesDir(null);
        if (base == null) {
            base = context.getFilesDir();
        }
        return new File(base, "backgrounds");
    }

    private static String getCustomBackgroundMime(Context context) {
        String mime = prefs(context).getString(PREF_CUSTOM_BACKGROUND_MIME, "");
        if (Tools.isValidString(mime)) {
            return mime;
        }
        String name = getCustomBackgroundFile(context).getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mp4") || name.endsWith(".webm") || name.endsWith(".mkv")) {
            return "video/*";
        }
        if (name.endsWith(".gif")) {
            return "image/gif";
        }
        return "image/*";
    }

    private static String extensionFor(Context context, Uri uri, String mime) {
        String extension = Tools.isValidString(mime)
                ? android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                : null;
        if (Tools.isValidString(extension)) {
            return extension;
        }
        String displayName = displayName(context, uri);
        int displayDot = displayName.lastIndexOf('.');
        if (displayDot >= 0 && displayDot < displayName.length() - 1) {
            return displayName.substring(displayDot + 1)
                    .replaceAll("[^a-zA-Z0-9]", "")
                    .toLowerCase(Locale.ROOT);
        }
        String path = uri.getPath();
        int dot = path == null ? -1 : path.lastIndexOf('.');
        if (dot >= 0 && dot < path.length() - 1) {
            return path.substring(dot + 1).replaceAll("[^a-zA-Z0-9]", "").toLowerCase(Locale.ROOT);
        }
        if (Tools.isValidString(mime) && mime.startsWith("video/")) {
            return "mp4";
        }
        if ("image/gif".equalsIgnoreCase(mime)) {
            return "gif";
        }
        return "png";
    }

    private static String displayName(Context context, Uri uri) {
        try (android.database.Cursor cursor = context.getContentResolver().query(
                uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME},
                null,
                null,
                null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (index >= 0) {
                    String value = cursor.getString(index);
                    return value == null ? "" : value;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return "";
    }

    private static String mimeForExtension(String extension) {
        if ("mp4".equals(extension)) return "video/mp4";
        if ("webm".equals(extension)) return "video/webm";
        if ("mkv".equals(extension)) return "video/x-matroska";
        if ("gif".equals(extension)) return "image/gif";
        String mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extension);
        return Tools.isValidString(mime) ? mime : "image/*";
    }

    private static SharedPreferences prefs(Context context) {
        if (LauncherPreferences.DEFAULT_PREF != null) {
            return LauncherPreferences.DEFAULT_PREF;
        }
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static final class BackgroundOption {
        final String key;
        final int drawableRes;
        final int number;
        final boolean plusOnly;
        final boolean animated;
        final boolean customPicker;

        BackgroundOption(String key, int drawableRes, int number) {
            this(key, drawableRes, number, false, false, false);
        }

        BackgroundOption(String key, int drawableRes, int number, boolean plusOnly, boolean animated,
                         boolean customPicker) {
            this.key = key;
            this.drawableRes = drawableRes;
            this.number = number;
            this.plusOnly = plusOnly;
            this.animated = animated;
            this.customPicker = customPicker;
        }
    }
}
