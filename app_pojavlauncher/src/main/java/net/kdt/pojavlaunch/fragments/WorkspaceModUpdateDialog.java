package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModBatch;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates;
import net.kdt.pojavlaunch.modloaders.modpacks.api.WorkspaceModUpdates.Update;
import net.kdt.pojavlaunch.utils.InstanceSummary;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.RestorePoints;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;

final class WorkspaceModUpdateDialog {
    private final Context context;
    private final String profileKey, versionId, loader, version;
    private final File mods;
    private final Runnable refresh;
    private AlertDialog dialog;
    private boolean closed;
    private FutureTask<Void> scan;
    private String minecraft;
    private boolean history;
    private RestorePoints.Point point;

    WorkspaceModUpdateDialog(Context context, String key, MinecraftProfile profile, File mods, Runnable refresh) {
        this.context = context;
        this.mods = mods;
        this.refresh = refresh;
        profileKey = key;
        versionId = profile.lastVersionId;
        InstanceSummary summary = new InstanceSummary(profile);
        loader = summary.loader;
        version = summary.version;
    }

    void close() {
        closed = true;
        if (scan != null) scan.cancel(true);
        if (dialog != null) dialog.dismiss();
    }

    private AlertDialog.Builder builder(int title) {
        return Tools.createStyledDialogBuilder(context).setTitle(title);
    }

    private void show(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = Tools.showStyledDialog(builder);
    }

    private void message(int message) {
        show(builder(R.string.workspace_updates_check).setMessage(message).setPositiveButton(android.R.string.ok, null));
    }

    private interface Work {
        Runnable run() throws IOException;
    }

    private void execute(int progress, int failure, Work work) {
        show(builder(R.string.workspace_updates_check).setMessage(progress).setCancelable(false));
        FutureTask<Void> task = new FutureTask<>(() -> {
            try {
                Runnable complete = work.run();
                Tools.runOnUiThread(() -> {
                    if (!closed) complete.run();
                });
            } catch (IOException | RuntimeException e) {
                Tools.runOnUiThread(() -> {
                    if (closed) return;
                    refresh.run();
                    message(e instanceof WorkspaceModBatch.RestoreRequired ? R.string.workspace_updates_recover : failure);
                });
            }
        }, null);
        if (failure == R.string.workspace_updates_profile) {
            scan = task;
            dialog.setCancelable(true);
            dialog.setOnCancelListener(d -> close());
        }
        PojavApplication.sExecutorService.execute(task);
    }

    private String resolveMinecraft() throws IOException {
        if (loader.isEmpty() || versionId == null || !versionId.matches("[a-zA-Z0-9._+-]+")
                || versionId.startsWith(".")) throw new IOException("Unknown profile");
        String id = versionId.toLowerCase(Locale.ROOT);
        String actual = id.contains("neoforge") ? "NeoForge" : id.contains("forge") ? "Forge"
                : id.contains("fabric") ? "Fabric" : id.contains("quilt") ? "Quilt" : "";
        if (!loader.equals(actual)) throw new IOException("Ambiguous loader");
        File json = new File(new File(Tools.DIR_HOME_VERSION, versionId), versionId + ".json");
        if (json.isFile()) {
            String parent = Tools.getVersionInfo(versionId, true).inheritsFrom;
            if (Tools.isValidString(parent)) {
                if (version != null && !version.equals(parent)) throw new IOException("Conflicting versions");
                return parent;
            }
        }
        if (version == null) throw new IOException("Unknown Minecraft version");
        return version;
    }

    void check() {
        execute(R.string.workspace_updates_checking, R.string.workspace_updates_profile, () -> {
            minecraft = resolveMinecraft();
            WorkspaceModUpdates lookup = new WorkspaceModUpdates(minecraft, loader,
                    context.getString(R.string.curseforge_api_key));
            history = RestorePoints.isEnabled(mods.getParentFile());
            WorkspaceModUpdates.Report report = lookup.check(new File(mods.getParentFile().getCanonicalFile(), "mods"));
            return () -> choose(report);
        });
    }

    private void choose(WorkspaceModUpdates.Report report) {
        List<Update> updates = report.updates;
        String note = context.getString(R.string.workspace_updates_skipped, report.skipped);
        if (report.partial) note += "\n" + context.getString(R.string.workspace_updates_partial);
        if (updates.isEmpty()) {
            show(builder(R.string.workspace_updates_check)
                    .setMessage(report.partial ? note :
                            context.getString(R.string.workspace_updates_none, loader, minecraft) + "\n" + note)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }
        String[] rows = new String[updates.size()];
        boolean[] selected = new boolean[rows.length];
        for (int i = 0; i < rows.length; i++) {
            Update update = updates.get(i);
            rows[i] = update.original.getName() + "\n" + update.provider + ": " + update.from + " \u2192 " + update.to;
        }
        TextView header = LauncherUi.label(context, loader + " \u00b7 Minecraft " + minecraft + "\n" + note,
                13, LauncherUi.MUTED);
        int pad = LauncherUi.dp(context, 16);
        header.setPadding(pad, pad, pad, pad / 2);
        header.setMaxLines(5);
        show(builder(R.string.workspace_updates_check).setCustomTitle(header)
                .setMultiChoiceItems(rows, selected, (d, index, checked) -> {
                    selected[index] = checked;
                    updateButtons(selected);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.workspace_updates_all, null)
                .setPositiveButton(R.string.workspace_updates_review, (d, which) -> {
                    List<Update> chosen = new ArrayList<>();
                    for (int i = 0; i < rows.length; i++) if (selected[i]) chosen.add(updates.get(i));
                    if (!chosen.isEmpty()) confirm(chosen);
                }));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            boolean all = true;
            for (boolean checked : selected) all &= checked;
            Arrays.fill(selected, !all);
            for (int i = 0; i < selected.length; i++) dialog.getListView().setItemChecked(i, !all);
            updateButtons(selected);
        });
        updateButtons(selected);
    }

    private void updateButtons(boolean[] selected) {
        int count = 0;
        for (boolean checked : selected) if (checked) count++;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(count > 0);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setText(count == selected.length
                ? R.string.workspace_updates_clear : R.string.workspace_updates_all);
    }

    private void confirm(List<Update> chosen) {
        long before = 0, after = 0;
        int paths = 0;
        for (Update update : chosen) {
            before += update.original.length();
            after += update.size;
            paths += update.original.getName().equals(update.filename) ? 1 : 2;
        }
        if (paths > RestorePoints.MAX_FILES || Math.max(before, after) > (long) RestorePoints.POINT_MIB << 20) {
            show(builder(R.string.workspace_updates_check)
                    .setMessage(context.getString(R.string.workspace_updates_limit, RestorePoints.MAX_FILES, RestorePoints.POINT_MIB))
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }
        String text = context.getString(R.string.workspace_updates_confirm, chosen.size(), loader, minecraft);
        if (!history) text += "\n\n" + context.getString(R.string.workspace_updates_history);
        show(builder(R.string.workspace_updates_apply).setMessage(text)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(history ? R.string.workspace_updates_apply : R.string.workspace_updates_enable,
                        (d, which) -> apply(chosen)));
    }

    private void apply(List<Update> chosen) {
        execute(R.string.workspace_updates_applying, R.string.workspace_updates_failed, () -> {
            File game = mods.getParentFile();
            String label = context.getString(R.string.workspace_updates_point, chosen.size());
            WorkspaceModBatch.apply(game, loader.toLowerCase(Locale.ROOT), chosen, (root, paths) -> {
                synchronized (RestorePoints.class) {
                    MinecraftProfile current = LauncherProfiles.mainProfileJson.profiles.get(profileKey);
                    if (current == null || !versionId.equals(current.lastVersionId)
                            || !root.equals(Tools.getGameDirPath(current).getCanonicalFile())
                            || !loader.equals(new InstanceSummary(current).loader)
                            || !minecraft.equals(resolveMinecraft())) throw new IOException("Profile changed");
                    if (!history) RestorePoints.setEnabled(root, true);
                    if (!RestorePoints.isEnabled(root)) throw new IOException("History disabled");
                    RestorePoints.capture(root, paths, label);
                    point = RestorePoints.list(root).get(0);
                    if (!label.equals(point.label)) throw new IOException("Missing restore point");
                }
            });
            return () -> {
                refresh.run();
                show(builder(R.string.workspace_updates_done).setMessage(R.string.workspace_updates_saved)
                        .setNegativeButton(R.string.workspace_updates_undo, (d, which) -> undo(game))
                        .setPositiveButton(android.R.string.ok, null));
            };
        });
    }

    private void undo(File game) {
        execute(R.string.workspace_updates_checking, R.string.workspace_updates_recover, () -> {
            RestorePoints.Preview plan = RestorePoints.preview(game, point);
            String text = context.getString(R.string.workspace_updates_preview,
                    android.text.TextUtils.join("\n", plan.recover), android.text.TextUtils.join("\n", plan.remove));
            return () -> show(builder(R.string.workspace_updates_undo).setMessage(text)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.workspace_updates_undo, (d, which) ->
                            execute(R.string.workspace_updates_applying, R.string.workspace_updates_recover, () -> {
                                RestorePoints.restore(game, plan, context.getString(R.string.workspace_updates_undo));
                                return () -> {
                                    refresh.run();
                                    message(R.string.workspace_updates_restored);
                                };
                            })));
        });
    }
}
