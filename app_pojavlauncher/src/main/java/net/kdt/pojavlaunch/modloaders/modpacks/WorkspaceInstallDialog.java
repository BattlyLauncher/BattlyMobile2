package net.kdt.pojavlaunch.modloaders.modpacks;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.modloaders.modpacks.api.DependencyPlan;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.util.ArrayList;
import java.util.List;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class WorkspaceInstallDialog extends Dialog {
    private final int width;

    private WorkspaceInstallDialog(Context context, int width) {
        super(context, R.style.Theme_AppCompat_Dialog);
        this.width = width;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = getWindow();
        window.setDimAmount(0.66f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        setCanceledOnTouchOutside(true);
    }

    WorkspaceInstallDialog(Context context, int layout, int maxWidthDp) {
        this(context, Math.min(context.getResources().getDisplayMetrics().widthPixels - 2 * dp(context, 10),
                dp(context, maxWidthDp)));
        Window window = getWindow();
        int inset = dp(context, 10);
        window.setBackgroundDrawable(new InsetDrawable(context.getDrawable(R.drawable.workspace_install_panel),
                0, inset, 0, inset));
        setContentView(layout);
        window.setLayout(width, WRAP_CONTENT);
    }

    static WorkspaceInstallDialog gallery(Context context, boolean multiple) {
        WorkspaceInstallDialog dialog = new WorkspaceInstallDialog(context, MATCH_PARENT);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowCompat.setDecorFitsSystemWindows(window, false);
        dialog.setContentView(R.layout.dialog_mod_preview_carousel);
        window.setLayout(MATCH_PARENT, MATCH_PARENT);

        View backdrop = dialog.findViewById(R.id.dialog_mod_gallery_backdrop);
        backdrop.setOnClickListener(v -> dialog.cancel());
        ViewCompat.setOnApplyWindowInsetsListener(backdrop, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });

        LinearLayout panel = dialog.findViewById(R.id.dialog_mod_gallery_panel);
        LinearLayout header = dialog.findViewById(R.id.dialog_mod_gallery_header);
        View navigation = dialog.findViewById(R.id.dialog_mod_gallery_navigation);
        if (!multiple) {
            navigation.setVisibility(View.GONE);
        } else {
            // Move only the controls, never the pager or its current page.
            panel.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                int w = r - l;
                float scale = v.getResources().getConfiguration().fontScale;
                boolean stack = w < dp(context, 300) || (b - t >= dp(context, 260)
                        && w < dp(context, 250) + dp(context, 130) * scale);
                if (stack == (navigation.getParent() == panel)) return;
                if (stack) {
                    header.removeView(navigation);
                    panel.addView(navigation, 1);
                } else {
                    panel.removeView(navigation);
                    header.addView(navigation, 1);
                }
            });
        }
        return dialog;
    }

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        hideGalleryBars();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideGalleryBars();
    }

    private void hideGalleryBars() {
        // The full-screen carousel has its own window, independent of the launcher.
        if (width != MATCH_PARENT) return;
        Window window = getWindow();
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
    }

    boolean compact() {
        return width < dp(getContext(), 500) * getContext().getResources().getConfiguration().fontScale;
    }

    void arrangeDetails() {
        if (!compact()) return;
        LinearLayout stats = findViewById(R.id.dialog_mod_stats);
        LinearLayout titles = (LinearLayout) stats.getParent();
        View badge = findViewById(R.id.dialog_mod_loader_badge);
        stats.removeView(badge);
        titles.addView(badge);

        LinearLayout columns = findViewById(R.id.dialog_mod_detail_columns);
        columns.setOrientation(LinearLayout.VERTICAL);
        findViewById(R.id.dialog_mod_fields).setLayoutParams(new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        LinearLayout.LayoutParams preview = new LinearLayout.LayoutParams(MATCH_PARENT, dp(getContext(), 156));
        preview.topMargin = dp(getContext(), 12);
        findViewById(R.id.dialog_mod_preview_container).setLayoutParams(preview);

        LinearLayout actions = findViewById(R.id.dialog_mod_actions);
        actions.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams summary = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        summary.bottomMargin = dp(getContext(), 9);
        findViewById(R.id.dialog_mod_dependency).setLayoutParams(summary);
        findViewById(R.id.dialog_mod_install_button).setLayoutParams(
                new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
    }

    void arrangeFilters(boolean loader, boolean minecraft, boolean preview) {
        boolean inline = !compact() && !loader && minecraft && !preview;
        LinearLayout fields = findViewById(R.id.dialog_mod_fields);
        fields.setOrientation(inline ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        View filters = findViewById(R.id.dialog_mod_filters);
        filters.setVisibility(loader || minecraft ? View.VISIBLE : View.GONE);
        filters.setLayoutParams(new LinearLayout.LayoutParams(inline ? 0 : MATCH_PARENT, WRAP_CONTENT, inline ? 1 : 0));
        LinearLayout.LayoutParams release = new LinearLayout.LayoutParams(inline ? 0 : MATCH_PARENT,
                WRAP_CONTENT, inline ? 2 : 0);
        if (inline) release.setMarginStart(dp(getContext(), 12));
        else if (loader || minecraft) release.topMargin = dp(getContext(), 9);
        findViewById(R.id.dialog_mod_release).setLayoutParams(release);
    }

    static WorkspaceInstallDialog selection(Context context, int title, int icon) {
        WorkspaceInstallDialog dialog = new WorkspaceInstallDialog(context, R.layout.dialog_workspace_selection, 490);
        TextView heading = dialog.findViewById(R.id.workspace_selection_title);
        heading.setText(title);
        heading.setCompoundDrawablesRelative(LauncherUi.icon(context, icon, 20, LauncherUi.MINT), null, null, null);
        dialog.findViewById(R.id.workspace_selection_close).setOnClickListener(v -> dialog.dismiss());
        return dialog;
    }

    void message(String text) {
        TextView message = findViewById(R.id.workspace_selection_message);
        message.setText(text);
        message.setVisibility(View.VISIBLE);
    }

    void actions(int label, Runnable confirm) {
        findViewById(R.id.workspace_selection_actions).setVisibility(View.VISIBLE);
        findViewById(R.id.workspace_selection_cancel).setOnClickListener(v -> dismiss());
        Button button = findViewById(R.id.workspace_selection_confirm);
        button.setText(label);
        button.setOnClickListener(v -> {
            dismiss();
            confirm.run();
        });
    }

    static WorkspaceInstallDialog loading(Context context) {
        WorkspaceInstallDialog dialog = selection(context, R.string.mod_dependency_loading, R.drawable.bui_boxes);
        dialog.findViewById(R.id.workspace_selection_progress).setVisibility(View.VISIBLE);
        dialog.show();
        return dialog;
    }

    void dependencies(DependencyPlan plan, String summary) {
        message(summary);
        LinearLayout rows = findViewById(R.id.workspace_selection_rows);
        if (!plan.unavailable.isEmpty()) {
            TextView missing = new TextView(getContext());
            missing.setText(getContext().getString(R.string.workspace_dep_missing) + ": "
                    + android.text.TextUtils.join(", ", plan.unavailable));
            missing.setTextColor(0xffffc28a);
            missing.setTextSize(13);
            missing.setPadding(0, 0, 0, dp(getContext(), 10));
            rows.addView(missing);
        }

        List<CheckBox> checks = new ArrayList<>();
        for (int i = 0; i < plan.entries.size(); i++) {
            int position = i;
            DependencyPlan.Entry entry = plan.entries.get(i);
            View row = LayoutInflater.from(getContext()).inflate(R.layout.item_workspace_dependency, rows, false);
            TextView name = row.findViewById(R.id.workspace_dependency_name);
            TextView version = row.findViewById(R.id.workspace_dependency_version);
            TextView kind = row.findViewById(R.id.workspace_dependency_kind);
            name.setText(entry.detail.title);
            version.setText(entry.detail.versionNames[entry.index]);
            kind.setText(entry.required ? R.string.workspace_dep_required : R.string.workspace_dep_optional);
            kind.setTextColor(entry.required ? LauncherUi.MINT : LauncherUi.MUTED);
            CheckBox check = row.findViewById(R.id.workspace_dependency_check);
            check.setChecked(entry.selected);
            checks.add(check);
            row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(CheckBox.class.getName());
                    info.setCheckable(true);
                    info.setChecked(check.isChecked());
                }
            });
            row.setOnClickListener(v -> {
                plan.select(position, !entry.selected);
                // Selecting a project can also select its transitive dependencies.
                for (int j = 0; j < checks.size(); j++) checks.get(j).setChecked(plan.entries.get(j).selected);
            });
            rows.addView(row);
        }
    }
}
