package com.kdt.mcgui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherUi;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

public final class DownloadProgressPanel extends ScrollView {
    private final LinearLayout body;
    public final BattlyProgressTaskView task;

    public DownloadProgressPanel(Context context, @StringRes int heading, @StringRes int message) {
        super(context);
        setVerticalScrollBarEnabled(true);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(context, 18), dp(context, 14), dp(context, 18), dp(context, 16));
        addView(body, LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.logo);
        header.addView(logo, dp(context, 30), dp(context, 30));
        TextView title = LauncherUi.label(context, context.getString(heading), 18, Color.WHITE);
        LauncherUi.title(title);
        ViewCompat.setAccessibilityHeading(title, true);
        title.setMaxLines(2);
        title.setPaddingRelative(dp(context, 10), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        body.addView(header);

        task = new BattlyProgressTaskView(context);
        LinearLayout.LayoutParams taskParams = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        taskParams.topMargin = dp(context, 12);
        body.addView(task, taskParams);

        TextView description = new TextView(context);
        description.setText(message);
        description.setTextColor(LauncherUi.MUTED);
        description.setTextSize(13);
        description.setLineSpacing(dp(context, 2), 1f);
        description.setPadding(0, dp(context, 10), 0, 0);
        body.addView(description);
    }

    public void addFooter(View footer, LinearLayout.LayoutParams params) {
        if (params.topMargin == 0) params.topMargin = dp(getContext(), 10);
        body.addView(footer, params);
    }

    public AlertDialog createDialog() {
        AlertDialog dialog = new AlertDialog.Builder(getContext(), R.style.BattlyDialog)
                .setView(this).setCancelable(false).create();
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window == null) return;
            window.setBackgroundDrawableResource(R.drawable.bg_battly_progress_panel);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            int width = Math.min(dp(getContext(), 560), getResources().getDisplayMetrics().widthPixels - dp(getContext(), 32));
            window.setLayout(width, LayoutParams.WRAP_CONTENT);
        });
        return dialog;
    }
}
