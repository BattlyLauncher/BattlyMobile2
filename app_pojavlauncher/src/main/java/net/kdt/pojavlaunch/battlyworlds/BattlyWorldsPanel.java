package net.kdt.pojavlaunch.battlyworlds;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.TooltipCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

/** In-game Worlds dialogs keep their heading and actions outside the scrolling content. */
final class BattlyWorldsPanel extends Dialog {
    static final int BASE = 0xff101a21;
    static final int SURFACE = 0xff19252c;
    static final int LINE = 0xff32424b;
    static final int ACTIVE = 0xff203d3a;
    static final int DANGER = 0xffffabac;

    final LinearLayout body;
    private final LinearLayout header;
    private final LinearLayout footer;
    private final ImageButton close;
    private final Activity activity;
    private final int maxWidth;

    BattlyWorldsPanel(Activity activity, int title, int icon, int maxWidth) {
        super(activity, R.style.BattlyDialog);
        this.activity = activity;
        this.maxWidth = maxWidth;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setTitle(title);
        Window window = getWindow();
        window.setBackgroundDrawable(LauncherUi.shape(activity, BASE, LINE, 8));
        window.setGravity(Gravity.CENTER);
        window.setDimAmount(0.58f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout root = new LinearLayout(activity) {
            @Override protected void onMeasure(int width, int height) {
                int limit = Math.min(dp(460), getResources().getDisplayMetrics().heightPixels - dp(28));
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) {
                    limit = Math.min(limit, MeasureSpec.getSize(height));
                }
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(Math.max(0, limit), MeasureSpec.AT_MOST));
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(6), dp(14), dp(14));
        header = row();
        TextView heading = text(title, 17, Color.WHITE);
        LauncherUi.title(heading);
        heading.setCompoundDrawablesRelative(LauncherUi.icon(activity, icon, 20, MINT), null, null, null);
        heading.setCompoundDrawablePadding(dp(8));
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(heading, weight(0));
        close = iconButton(R.drawable.ic_close_white, R.string.mod_detail_close, this::cancel);
        header.addView(close);
        root.addView(header, full(0));
        body = column();
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(body, MATCH_PARENT, WRAP_CONTENT);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1));
        footer = row();
        footer.setVisibility(View.GONE);
        root.addView(footer, full(10));
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        int width = activity.getResources().getDisplayMetrics().widthPixels;
        int hostWidth = activity.getWindow().getDecorView().getWidth();
        if (hostWidth > 0) width = Math.min(width, hostWidth);
        getWindow().setLayout(Math.min(dp(maxWidth), Math.max(1, width - dp(28))), WRAP_CONTENT);
    }

    int dp(int value) {
        return LauncherUi.dp(activity, value);
    }

    boolean narrow() {
        return activity.getResources().getConfiguration().screenWidthDp < 540
                || activity.getResources().getConfiguration().fontScale > 1.3f;
    }

    LinearLayout.LayoutParams full(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    LinearLayout.LayoutParams weight(int start) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f);
        p.setMarginStart(dp(start));
        return p;
    }

    LinearLayout column() {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        return row;
    }

    TextView text(int label, int size, int color) {
        TextView text = new TextView(activity);
        if (label != 0) text.setText(label);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(Gravity.CENTER_VERTICAL);
        return text;
    }

    void message(CharSequence message) {
        TextView text = text(0, 14, MUTED);
        text.setText(message);
        body.addView(text, full(6));
    }

    // Keep the header and actions fixed, but let long inventories recycle their rows.
    ListView listWithBodyHeader() {
        ScrollView scroll = (ScrollView) body.getParent();
        LinearLayout root = (LinearLayout) scroll.getParent();
        int index = root.indexOfChild(scroll);
        scroll.removeView(body);
        root.removeView(scroll);
        ListView list = new ListView(activity);
        body.setLayoutParams(new ListView.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        list.addHeaderView(body, null, false);
        root.addView(list, index, scroll.getLayoutParams());
        return list;
    }

    ImageButton iconButton(int icon, int label, Runnable action) {
        ImageButton button = new ImageButton(activity);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(42)));
        button.setBackground(LauncherUi.shape(activity, BASE, 0, 6));
        button.setImageResource(icon);
        button.setColorFilter(MUTED);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(dp(11), dp(11), dp(11), dp(11));
        button.setContentDescription(activity.getString(label));
        TooltipCompat.setTooltipText(button, button.getContentDescription());
        button.setOnClickListener(v -> action.run());
        LauncherMotion.press(button);
        return button;
    }

    void tool(int icon, int label, Runnable action) {
        header.addView(iconButton(icon, label, action), header.indexOfChild(close));
    }

    TextView action(int label, int icon, boolean primary) {
        TextView button = text(label, 13, Color.WHITE);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(9), dp(6), dp(9), dp(6));
        button.setMinHeight(dp(42));
        button.setCompoundDrawablePadding(dp(6));
        button.setFocusable(true);
        LauncherMotion.press(button);
        style(button, icon, primary ? MINT : SURFACE, primary ? 0xff0b2021 : Color.WHITE);
        return button;
    }

    void style(TextView button, int icon, int background, int foreground) {
        button.setTextColor(foreground);
        button.setBackground(LauncherUi.shape(activity, background,
                background == ACTIVE ? MINT : background == SURFACE ? LINE : 0, 6));
        button.setCompoundDrawablesRelative(icon == 0 ? null
                : LauncherUi.icon(activity, icon, 17, foreground), null, null, null);
    }

    TextView footerAction(int label, int icon, boolean primary, Runnable action) {
        TextView button = action(label, icon, primary);
        button.setOnClickListener(v -> action.run());
        footer.setVisibility(View.VISIBLE);
        footer.addView(button, weight(footer.getChildCount() == 0 ? 0 : 8));
        return button;
    }

    void setSubmitting(boolean submitting) {
        setCancelable(!submitting);
        close.setEnabled(!submitting);
        for (int i = 0; i < footer.getChildCount(); i++) {
            footer.getChildAt(i).setEnabled(!submitting);
        }
        footer.setAlpha(submitting ? 0.5f : 1f);
    }

    void cancelAction() {
        footerAction(R.string.global_cancel, 0, false, this::cancel);
    }

    void done() {
        footerAction(android.R.string.ok, R.drawable.bui_check, true, this::dismiss);
    }

    void confirm(int label, Runnable action) {
        footerAction(label, 0, true, () -> {
            dismiss();
            action.run();
        });
    }

    EditText field(int hint, int icon) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setHintTextColor(MUTED);
        input.setTextColor(Color.WHITE);
        input.setTextSize(14);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setMinHeight(dp(44));
        input.setBackground(LauncherUi.shape(activity, SURFACE, LINE, 6));
        input.setPadding(dp(12), dp(7), dp(12), dp(7));
        if (icon != 0) {
            input.setCompoundDrawablesRelative(LauncherUi.icon(activity, icon, 17, MUTED), null, null, null);
            input.setCompoundDrawablePadding(dp(8));
        }
        return input;
    }

    SwitchCompat toggle(int label) {
        SwitchCompat toggle = new SwitchCompat(activity);
        toggle.setText(label);
        toggle.setTextColor(Color.WHITE);
        toggle.setTextSize(13);
        toggle.setSwitchPadding(dp(8));
        toggle.setMinHeight(dp(40));
        toggle.setShowText(false);
        int[][] states = {{android.R.attr.state_checked}, {}};
        toggle.setThumbTintList(new ColorStateList(states, new int[]{MINT, MUTED}));
        toggle.setTrackTintList(new ColorStateList(states, new int[]{0xff397561, 0xff445660}));
        return toggle;
    }

    SeekBar slider(int max) {
        SeekBar slider = new SeekBar(activity);
        slider.setMax(max);
        slider.setProgressTintList(ColorStateList.valueOf(MINT));
        slider.setThumbTintList(ColorStateList.valueOf(MINT));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(LINE));
        return slider;
    }

    LinearLayout user(String username) {
        LinearLayout row = row();
        row.setPadding(dp(10), dp(6), dp(8), dp(6));
        row.setBackground(LauncherUi.shape(activity, SURFACE, 0, 6));
        row.setMinimumHeight(dp(50));
        row.setFocusable(true);
        row.setLayoutParams(full(5));
        ImageView avatar = new ImageView(activity);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(LauncherUi.shape(activity, LINE, 0, 6));
        avatar.setClipToOutline(true);
        BattlyWorldsAvatarLoader.load(avatar, username);
        row.addView(avatar, dp(32), dp(32));
        row.addView(LauncherUi.label(activity, username, 14, Color.WHITE), weight(10));
        LauncherMotion.press(row);
        return row;
    }
}
