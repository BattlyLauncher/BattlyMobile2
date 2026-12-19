package net.kdt.pojavlaunch.customcontrols.handleview;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherUi;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

public final class ControlEditorPanel {
    private ControlEditorPanel() {}

    // Style only the editor's instance of the side panel, not the in-game quick settings.
    public static TextView style(View content, int label, int icon) {
        ViewGroup panel = (ViewGroup) content.getParent().getParent();
        Context context = content.getContext();
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) panel.getLayoutParams();
        params.width = Math.min(dp(context, 326),
                Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.46f));
        params.topMargin = params.bottomMargin = dp(context, 12);
        panel.setLayoutParams(params);
        panel.setBackgroundResource(R.drawable.bg_ingame_drawer);

        TextView title = panel.findViewById(R.id.side_dialog_title_textview);
        title.setVisibility(View.VISIBLE);
        title.setText(label);
        LauncherUi.title(title);
        title.setTextSize(16);
        title.setTextColor(0xffffffff);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPaddingRelative(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9));
        title.setCompoundDrawablePadding(dp(context, 8));
        title.setCompoundDrawablesRelative(LauncherUi.icon(context, icon, 18, LauncherUi.MINT), null, null, null);
        View divider = panel.findViewById(R.id.side_dialog_title_divider);
        divider.setVisibility(View.VISIBLE);
        divider.getLayoutParams().height = dp(context, 1);
        divider.setBackgroundColor(0xff2a3941);
        return title;
    }
}
