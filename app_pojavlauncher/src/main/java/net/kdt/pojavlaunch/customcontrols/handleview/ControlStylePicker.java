package net.kdt.pojavlaunch.customcontrols.handleview;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlJoystickData;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlSkin;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlSkin.Style;
import net.kdt.pojavlaunch.utils.LauncherUi;

final class ControlStylePicker {
    interface Listener {
        void onStyleChanged(TextView accent, boolean custom);
    }

    private final View fields, confirmation;
    private final LinearLayout options;
    private final TextView accent;
    private final Listener listener;
    private ControlInterface target;

    ControlStylePicker(View fields, Listener listener) {
        this.fields = fields;
        this.listener = listener;
        options = fields.findViewById(R.id.ctrl_style_options);
        accent = fields.findViewById(R.id.ctrl_style_accent);
        confirmation = fields.findViewById(R.id.ctrl_style_confirm);
        fields.findViewById(R.id.ctrl_style_all).setOnClickListener(v ->
                confirmation.setVisibility(confirmation.isShown() ? View.GONE : View.VISIBLE));
        fields.findViewById(R.id.ctrl_style_cancel).setOnClickListener(v -> confirmation.setVisibility(View.GONE));
        View apply = fields.findViewById(R.id.ctrl_style_apply);
        Context context = fields.getContext();
        apply.setBackground(LauncherUi.shape(context, LauncherUi.MINT, 0, 6));
        apply.setOnClickListener(v -> applyToAll());

        for (Style style : Style.values()) {
            String title = style == Style.CLASSIC ? context.getString(R.string.home_pose_classic)
                    : style.id.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + style.id.substring(1);
            TextView tile = LauncherUi.label(context, title, 12, LauncherUi.MUTED);
            tile.setGravity(Gravity.CENTER);
            tile.setFocusable(true);
            tile.setTag(style);
            int pad = LauncherUi.dp(context, 6);
            tile.setPadding(0, pad, 0, pad);
            tile.setCompoundDrawablePadding(LauncherUi.dp(context, 4));
            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(tile, 9, 12, 1, TypedValue.COMPLEX_UNIT_SP);
            tile.setOnClickListener(v -> select(style));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, LauncherUi.dp(context, 68), 1f);
            if (options.getChildCount() != 0) params.setMarginStart(LauncherUi.dp(context, 5));
            options.addView(tile, params);
        }
    }

    void bind(ControlInterface control) {
        target = control;
        boolean supported = ControlSkin.supports(control.getProperties());
        fields.setVisibility(supported ? View.VISIBLE : View.GONE);
        confirmation.setVisibility(View.GONE);
        if (!supported) return;
        ControlData data = control.getProperties();
        Style current = Style.of(data);
        for (int i = 0; i < options.getChildCount(); i++) {
            TextView tile = (TextView) options.getChildAt(i);
            Style style = (Style) tile.getTag();
            boolean selected = style == current;
            tile.setSelected(selected);
            tile.setTextColor(selected ? LauncherUi.MINT : LauncherUi.MUTED);
            tile.setBackground(LauncherUi.shape(tile.getContext(), selected ? 0xff203d37 : 0xff17232a,
                    selected ? LauncherUi.MINT : 0xff34434b, 6));
            updatePreview(tile, style, selected && style != Style.CLASSIC ? ControlSkin.accent(data) : style.accent);
        }
        accent.setVisibility(current == Style.CLASSIC ? View.GONE : View.VISIBLE);
        listener.onStyleChanged(accent, current != Style.CLASSIC);
    }

    private void updatePreview(TextView tile, Style style, int color) {
        tile.setCompoundDrawables(null, ControlSkin.preview(style, target.getProperties() instanceof ControlJoystickData,
                LauncherUi.dp(tile.getContext(), 34), color), null, null);
    }

    private void select(Style style) {
        ControlData data = target.getProperties();
        if (style == Style.of(data)) return;
        data.controlStyle = style.id;
        data.styleAccent = null;
        target.setBackground();
        target.getControlLayoutParent().setModified(true);
        bind(target);
    }

    void setAccent(int color) {
        ControlData data = target.getProperties();
        Style style = Style.of(data);
        if (style == Style.CLASSIC || !ControlSkin.supports(data)) return;
        int opaque = color | 0xff000000;
        if (opaque == ControlSkin.accent(data)) return;
        data.styleAccent = opaque;
        target.setBackground();
        target.getControlLayoutParent().setModified(true);
        updatePreview(options.findViewWithTag(style), style, data.styleAccent);
        listener.onStyleChanged(accent, true);
    }

    private void applyToAll() {
        ControlData source = target.getProperties();
        Style style = Style.of(source);
        for (ControlInterface control : target.getControlLayoutParent().getButtonChildren()) {
            ControlData data = control.getProperties();
            if (!ControlSkin.supports(data)) continue;
            data.controlStyle = style.id;
            data.styleAccent = style == Style.CLASSIC ? null : source.styleAccent;
            control.setBackground();
        }
        target.getControlLayoutParent().setModified(true);
        confirmation.setVisibility(View.GONE);
    }
}
