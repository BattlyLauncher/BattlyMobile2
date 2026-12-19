package net.kdt.pojavlaunch.battlyworlds;

import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.battlyworlds.WorldsCatalog.Project;
import net.kdt.pojavlaunch.battlyworlds.WorldsContent.Artifact;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class WorldsContentPanel extends BaseAdapter {
    private final Activity activity;
    final BattlyWorldsPanel panel;
    final ListView list;
    private final WorldsCatalog catalog;
    private final Map<Artifact, Project> projects = new HashMap<>();
    private List<Artifact> files = Collections.emptyList();
    private List<String> localNames = Collections.emptyList();
    BattlyWorldsPanel detail;
    private Artifact selected;

    private WorldsContentPanel(Activity activity) {
        this.activity = activity;
        panel = new BattlyWorldsPanel(activity, R.string.worlds_shared_files, R.drawable.bui_boxes, 510);
        catalog = new WorldsCatalog(activity);
        panel.setOnDismissListener(d -> {
            catalog.close();
            if (detail != null) detail.dismiss();
        });
        list = panel.listWithBodyHeader();
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(panel.dp(5));
        list.setSelector(android.R.color.transparent);
        list.setAdapter(this);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Object item = parent.getItemAtPosition(position);
            if (item instanceof Artifact) showDetail((Artifact) item);
        });
    }

    static WorldsContentPanel guest(Activity activity, WorldsContent content, String version, Runnable join) {
        WorldsContentPanel screen = new WorldsContentPanel(activity);
        long bytes = 0;
        for (Artifact file : content.files) bytes += file.size;
        TextView summary = screen.panel.text(0, 13, MUTED);
        summary.setText(activity.getString(R.string.worlds_content_confirm, content.files.size(),
                Formatter.formatFileSize(activity, bytes), version));
        summary.setPadding(0, 0, 0, screen.panel.dp(5));
        screen.panel.body.addView(summary);
        screen.panel.cancelAction();
        screen.panel.confirm(R.string.worlds_download_join, join);
        screen.panel.show();
        screen.display(content);
        return screen;
    }

    static void host(Activity activity, String code, List<String> names) {
        WorldsContentPanel screen = new WorldsContentPanel(activity);
        screen.localNames = names;
        screen.notifyDataSetChanged();
        screen.panel.done();
        screen.panel.show();
        Context context = activity.getApplicationContext();
        PojavApplication.sExecutorService.execute(() -> {
            try {
                WorldsContent content = BattlyWorldsInvites.hostContent(context, code);
                if (content != null) Tools.MAIN_HANDLER.post(() -> {
                    if (screen.visible()) screen.display(content);
                });
            } catch (Exception ignored) {
                // Keep the host's local filenames even when the room cannot be refreshed.
            }
        });
    }

    private boolean visible() {
        return panel.isShowing() && !activity.isFinishing() && !activity.isDestroyed();
    }

    private void display(WorldsContent content) {
        files = content.files;
        notifyDataSetChanged();
        catalog.load(files, (file, project) -> {
            if (!visible()) return;
            projects.put(file, project);
            for (int i = 0; i < list.getChildCount(); i++) {
                Object tag = list.getChildAt(i).getTag();
                if (tag instanceof Row && ((Row) tag).bound == file) {
                    ((Row) tag).bind(file, file.name);
                    break;
                }
            }
            if (selected == file && detail != null && detail.isShowing()) fillDetail();
        });
    }

    @Override public int getCount() { return files.isEmpty() ? localNames.size() : files.size(); }
    @Override public Artifact getItem(int position) { return files.isEmpty() ? null : files.get(position); }
    @Override public long getItemId(int position) { return position; }
    @Override public boolean areAllItemsEnabled() { return false; }
    @Override public boolean isEnabled(int position) { return !files.isEmpty(); }

    @Override public View getView(int position, View recycled, ViewGroup parent) {
        Row row = recycled == null ? new Row(false) : (Row) recycled.getTag();
        Artifact file = getItem(position);
        row.bind(file, file == null ? localNames.get(position) : file.name);
        return row.root;
    }

    private void showDetail(Artifact file) {
        selected = file;
        detail = new BattlyWorldsPanel(activity, file.mod() ? R.string.worlds_mod_details
                : R.string.worlds_pack_details, file.mod() ? R.drawable.bui_box : R.drawable.bui_layers, 460);
        detail.setOnDismissListener(d -> {
            if (detail == d) {
                selected = null;
                detail = null;
            }
        });
        fillDetail();
        detail.done();
        detail.show();
    }

    private void fillDetail() {
        detail.body.removeAllViews();
        Row heading = new Row(true);
        heading.bind(selected, selected.name);
        detail.body.addView(heading.root, detail.full(0));
        Project project = projects.get(selected);
        if (project != null && !project.summary.isEmpty()) detail.message(project.summary);
        field(R.string.worlds_catalog_file, selected.name);
        field(R.string.worlds_catalog_sha, selected.sha256);
    }

    private void field(int label, String value) {
        detail.body.addView(detail.text(label, 12, MINT), detail.full(12));
        TextView text = detail.text(0, 13, MUTED);
        text.setText(value);
        text.setTextIsSelectable(true);
        detail.body.addView(text, detail.full(2));
    }

    private final class Row {
        final LinearLayout root = panel.row();
        final ImageView logo = new ImageView(activity);
        final TextView name = panel.text(0, 15, Color.WHITE);
        final TextView info = panel.text(0, 12, MUTED);
        final ImageView arrow = new ImageView(activity);
        final boolean expanded;
        Artifact bound;
        String logoUrl;

        Row(boolean expanded) {
            this.expanded = expanded;
            root.setTag(this);
            root.setBackground(LauncherUi.shape(activity, BattlyWorldsPanel.SURFACE, 0, 7));
            root.setPadding(panel.dp(9), panel.dp(8), panel.dp(9), panel.dp(8));
            logo.setBackground(LauncherUi.shape(activity, BattlyWorldsPanel.ACTIVE, 0, 6));
            logo.setClipToOutline(true);
            logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            int size = panel.dp(expanded ? 54 : 40);
            root.addView(logo, size, size);
            LinearLayout labels = panel.column();
            name.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            if (!expanded) {
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
            }
            labels.addView(name, panel.full(0));
            info.setCompoundDrawablePadding(panel.dp(5));
            labels.addView(info, panel.full(2));
            root.addView(labels, panel.weight(10));
            arrow.setImageResource(R.drawable.bui_chevron_right);
            arrow.setColorFilter(MUTED);
            root.addView(arrow, panel.dp(18), panel.dp(18));
        }

        void bind(Artifact file, String filename) {
            bound = file;
            Project project = projects.get(file);
            boolean mod = file == null ? filename.endsWith(".jar") : file.mod();
            name.setText(project == null ? filename : project.title);
            Drawable fallback = LauncherUi.icon(activity, mod ? R.drawable.bui_box : R.drawable.bui_layers, 22, MINT);
            String url = project == null ? null : project.logo;
            if (url == null) {
                if (logoUrl != null) Glide.with(logo).clear(logo);
                logo.setImageDrawable(fallback);
            } else if (!url.equals(logoUrl)) {
                Glide.with(logo).asBitmap().load(url).centerCrop()
                        .placeholder(fallback).error(fallback).into(logo);
            }
            logoUrl = url;
            arrow.setVisibility(expanded || file == null ? View.GONE : View.VISIBLE);
            info.setVisibility(file == null ? View.GONE : View.VISIBLE);
            if (file == null) return;
            int icon = file.modrinth() ? R.drawable.ic_modrinth : R.drawable.ic_curseforge;
            info.setCompoundDrawablesRelative(LauncherUi.icon(activity, icon, 15, 0), null, null, null);
            int kind = mod ? R.string.worlds_kind_mod : file.enabled
                    ? R.string.worlds_kind_pack_active : R.string.worlds_kind_pack;
            info.setText(activity.getString(R.string.worlds_catalog_line, file.modrinth() ? "Modrinth" : "CurseForge",
                    activity.getString(kind), Formatter.formatShortFileSize(activity, file.size)));
        }
    }
}
