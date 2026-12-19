package net.kdt.pojavlaunch.customcontrols;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDialog;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherUi;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

public final class ControlDialog extends AppCompatDialog {
    private final Button cancel;
    private final Button confirm;
    private final int width;

    public ControlDialog(Context context, int title, int icon) {
        super(context, R.style.BattlyDialog);
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_control_action);
        Window window = getWindow();
        window.setBackgroundDrawableResource(R.drawable.bg_ingame_drawer);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        width = Math.min(dp(context, 480), context.getResources().getDisplayMetrics().widthPixels - dp(context, 28));
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        TextView heading = findViewById(R.id.control_dialog_title);
        heading.setText(title);
        heading.setCompoundDrawablesRelative(LauncherUi.icon(context, icon, 20, LauncherUi.MINT), null, null, null);
        cancel = findViewById(R.id.control_dialog_cancel);
        confirm = findViewById(R.id.control_dialog_confirm);
        cancel.setOnClickListener(v -> dismiss());
        setCanceledOnTouchOutside(true);
    }

    public void message(CharSequence text) {
        TextView message = findViewById(R.id.control_dialog_message);
        message.setText(text);
    }

    public void body(View view) {
        FrameLayout content = findViewById(R.id.control_dialog_content);
        content.removeAllViews();
        content.addView(view, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public void hideCancel() {
        cancel.setVisibility(View.GONE);
    }

    public void secondary(int label, Runnable action) {
        cancel.setText(label);
        cancel.setOnClickListener(v -> {
            dismiss();
            action.run();
        });
    }

    public void primary(int label, int icon, View.OnClickListener action) {
        confirm.setText(label);
        confirm.setVisibility(View.VISIBLE);
        confirm.setCompoundDrawablesRelative(LauncherUi.icon(getContext(), icon, 17, 0xff0b2021), null, null, null);
        confirm.setOnClickListener(action);
    }

    @Override public void show() {
        if (confirm.getVisibility() == View.VISIBLE && cancel.getVisibility() == View.VISIBLE) {
            cancel.measure(0, 0);
            confirm.measure(0, 0);
            if (cancel.getMeasuredWidth() + confirm.getMeasuredWidth() + dp(getContext(), 42) > width) {
                LinearLayout actions = findViewById(R.id.control_dialog_actions);
                actions.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) confirm.getLayoutParams();
                params.setMarginStart(0);
                params.topMargin = dp(getContext(), 8);
            }
        }
        super.show();
    }
}
