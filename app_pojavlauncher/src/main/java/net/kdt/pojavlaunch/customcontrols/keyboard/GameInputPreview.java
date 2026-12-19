package net.kdt.pojavlaunch.customcontrols.keyboard;

import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Mirrors the IME buffer without taking input focus or sending any game events. */
public final class GameInputPreview {
    private final View editor;
    private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::position;
    private FrameLayout host;
    private TextView label;

    public GameInputPreview(View editor) {
        this.editor = editor;
    }

    public void update(CharSequence text) {
        if (TextUtils.isEmpty(text) || !editor.isAttachedToWindow() || !editor.hasFocus()) {
            close();
            return;
        }
        if (label == null) {
            View container = editor.getRootView().findViewById(android.R.id.content);
            if (!(container instanceof FrameLayout)) return;
            host = (FrameLayout) container;
            label = new TextView(editor.getContext());
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.START);
            label.setTextColor(Color.WHITE);
            label.setTextSize(15);
            label.setPadding(dp(12), dp(6), dp(12), dp(6));
            label.setElevation(dp(18));
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            GradientDrawable background = new GradientDrawable();
            background.setColor(0xF21B2430);
            background.setCornerRadius(dp(7));
            label.setBackground(background);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            params.leftMargin = params.rightMargin = dp(20);
            host.addView(label, params);
            host.getViewTreeObserver().addOnGlobalLayoutListener(layoutListener);
        }
        label.setText(text);
        position();
    }

    public void close() {
        if (label == null) return;
        ViewTreeObserver observer = host.getViewTreeObserver();
        if (observer.isAlive()) observer.removeOnGlobalLayoutListener(layoutListener);
        host.removeView(label);
        label = null;
        host = null;
    }

    private void position() {
        if (label == null) return;
        Rect visible = new Rect();
        host.getWindowVisibleDisplayFrame(visible);
        int[] location = new int[2];
        host.getLocationOnScreen(location);
        int overlap = Math.max(0, location[1] + host.getHeight() - visible.bottom);
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(host);
        boolean keyboard = overlap > dp(90) || (insets != null
                && insets.isVisible(WindowInsetsCompat.Type.ime()));
        label.setVisibility(keyboard && editor.hasFocus() ? View.VISIBLE : View.INVISIBLE);
        label.setTranslationY(-overlap - dp(6));
    }

    private int dp(int value) {
        return Math.round(editor.getResources().getDisplayMetrics().density * value);
    }
}
