package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.OneShotPreDrawListener;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import net.kdt.pojavlaunch.R;

public final class LauncherUi {
    public static final int MINT = 0xff92efd2;
    public static final int MUTED = 0xffc4cfd5;
    private LauncherUi() {}

    public static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    public static Drawable shape(Context c, int color, int border, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c, radius));
        if (border != 0) bg.setStroke(dp(c, 1), border);
        return new RippleDrawable(ColorStateList.valueOf(0x24ffffff), bg, null);
    }

    public static Drawable icon(Context c, int res, int size, int tint) {
        Drawable d = AppCompatResources.getDrawable(c, res).mutate();
        d.setBounds(0, 0, dp(c, size), dp(c, size));
        if (tint != 0) DrawableCompat.setTint(d, tint);
        return d;
    }

    public static TextView label(Context c, CharSequence text, int size, int color) {
        TextView t = new androidx.appcompat.widget.AppCompatTextView(c);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        t.setCompoundDrawablePadding(dp(c, 6));
        return t;
    }

    public static void styleField(android.widget.EditText input) {
        Context context = input.getContext();
        input.setBackgroundResource(R.drawable.bui_field);
        input.setTextColor(0xffffffff);
        input.setHintTextColor(MUTED);
        input.setTextSize(14);
        input.setImeOptions(input.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        int inset = dp(context, 12);
        input.setPadding(inset, 0, inset, 0);
        input.setMinHeight(dp(context, 44));
    }

    public static android.widget.FrameLayout dialogField(android.widget.EditText input) {
        styleField(input);
        Context context = input.getContext();
        int inset = dp(context, 12);
        android.widget.FrameLayout field = new android.widget.FrameLayout(context);
        field.setPadding(2 * inset, inset, 2 * inset, inset);
        field.addView(input, android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        return field;
    }

    public static void title(TextView t) {
        t.setTypeface(ResourcesCompat.getFont(t.getContext(), R.font.poppins_bold));
    }

    public static TextView rail(android.widget.LinearLayout sidebar, int title, int icon, boolean artwork) {
        Context c = sidebar.getContext();
        TextView t = label(c, c.getString(title), 13, MUTED);
        t.setPaddingRelative(dp(c, 9), 0, dp(c, 6), 0);
        t.setCompoundDrawablePadding(dp(c, 9));
        t.setCompoundDrawablesRelative(icon(c, icon, artwork ? 22 : 17, artwork ? 0 : MUTED), null, null, null);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                t, 10, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LauncherMotion.press(t);
        sidebar.addView(t, -1, dp(c, 40));
        return t;
    }

    public static void mark(TextView t, boolean selected) {
        if (t.isSelected() == selected && t.getBackground() instanceof RippleDrawable) return;
        t.setSelected(selected);
        if (selected) LauncherMotion.select(t);
        t.setTextColor(selected ? MINT : MUTED);
        t.setBackground(shape(t.getContext(), selected ? 0xff203d3a : 0, 0, 6));
    }

    public static void initNavigation(View root) {
        Context c = root.getContext();
        int width = c.getResources().getConfiguration().screenWidthDp;
        root.findViewById(R.id.bui_brand).setVisibility(width < 600 ? View.GONE : View.VISIBLE);
        LinearLayout bar = root.findViewById(R.id.top_actions);
        for (int i = 0; i < bar.getChildCount(); i++) {
            TextView tab = (TextView) bar.getChildAt(i);
            tab.setContentDescription(tab.getText());
            tab.setBackground(shape(c, 0, 0, 0));
        }
        // Only recompute icon-only layout on a resize, not on every tab change.
        bar.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r <= l || r - l == oldR - oldL) return;
            int required = 0;
            for (int i = 0; i < bar.getChildCount(); i++) {
                TextView tab = (TextView) bar.getChildAt(i);
                required += (int) Math.ceil(tab.getPaint().measureText(tab.getContentDescription().toString()))
                        + dp(c, 24);
            }
            int pad = Math.min(dp(c, 12), (bar.getWidth() - required) / (2 * bar.getChildCount()));
            boolean compact = pad < dp(c, 6);
            int slot = bar.getWidth() / bar.getChildCount();
            int inset = compact ? Math.max(0, (slot - dp(c, 18)) / 2) : pad;
            for (int i = 0; i < bar.getChildCount(); i++) {
                TextView tab = (TextView) bar.getChildAt(i);
                tab.setMinWidth(compact ? slot : 0);
                tab.setMaxWidth(compact ? slot : Integer.MAX_VALUE);
                tab.setText(compact ? null : tab.getContentDescription());
                tab.setCompoundDrawablePadding(compact ? 0 : dp(c, 5));
                tab.setPaddingRelative(inset, 0, inset, 0);
            }
            positionMarker(root, bar);
        });
    }

    private static void positionMarker(View root, LinearLayout bar) {
        OneShotPreDrawListener.add(bar, () -> {
            View selected = null;
            for (int i = 0; i < bar.getChildCount(); i++) {
                if (bar.getChildAt(i).isSelected()) selected = bar.getChildAt(i);
            }
            LauncherMotion.marker(root.findViewById(R.id.bui_tab_marker), selected);
        });
    }

    public static void navigation(View root, int currentId) {
        LinearLayout bar = root.findViewById(R.id.top_actions);
        for (int i = 0; i < bar.getChildCount(); i++) {
            TextView tab = (TextView) bar.getChildAt(i);
            boolean active = tab.getId() == currentId;
            int color = active ? MINT : MUTED;
            if (tab.isSelected() == active && tab.getCurrentTextColor() == color) continue;
            tab.setSelected(active);
            tab.setTextColor(color);
            DrawableCompat.setTint(tab.getCompoundDrawablesRelative()[0].mutate(), color);
        }
        positionMarker(root, bar);
    }
}
