package net.kdt.pojavlaunch.battlyworlds;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class BattlyWorldsInviteShare {
    private BattlyWorldsInviteShare() {}

    static BattlyWorldsPanel show(Activity activity, String code) {
        String link = BattlyWorldsInviteLink.create(code);
        BattlyWorldsPanel panel = new BattlyWorldsPanel(activity, R.string.bw_link_share_title,
                R.drawable.bui_share_2, 496);
        LinearLayout row = panel.row();
        panel.body.addView(row, panel.full(4));
        ImageView preview = new ImageView(activity);
        preview.setContentDescription(activity.getString(R.string.bw_link_qr_description, code));
        int side = Math.min(panel.dp(192), activity.getResources().getDisplayMetrics().heightPixels
                - panel.dp(110));
        side = Math.min(side, activity.getResources().getDisplayMetrics().widthPixels / 3);
        side = Math.max(panel.dp(96), side);
        row.addView(preview, side, side);
        LinearLayout actions = panel.column();
        row.addView(actions, panel.weight(14));
        TextView label = panel.text(0, 18, LauncherUi.MINT);
        label.setText(code);
        LauncherUi.title(label);
        actions.addView(label, panel.full(0));
        actions.addView(panel.text(R.string.bw_link_access, 13, LauncherUi.MUTED), panel.full(4));
        TextView text = panel.action(R.string.bw_link_share_text, R.drawable.bui_share_2, true);
        actions.addView(text, panel.full(10));
        text.setOnClickListener(v -> send(activity, new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)));
        TextView image = panel.action(R.string.bw_link_share_qr, R.drawable.bui_scan, false);
        actions.addView(image, panel.full(6));
        image.setEnabled(false);
        image.setAlpha(0.5f);
        panel.show();

        PojavApplication.sExecutorService.execute(() -> {
            try {
                int size = BattlyWorldsInviteQr.SIZE;
                Bitmap qr = Bitmap.createBitmap(BattlyWorldsInviteQr.pixels(code),
                        size, size, Bitmap.Config.ARGB_8888);
                Tools.MAIN_HANDLER.post(() -> {
                    if (!panel.isShowing()) return;
                    preview.setImageBitmap(qr);
                    image.setEnabled(true);
                    image.setAlpha(1f);
                    image.setOnClickListener(v -> shareImage(activity, panel, image, qr));
                });
            } catch (Exception e) {
                Tools.MAIN_HANDLER.post(() -> {
                    if (!panel.isShowing()) return;
                    row.removeView(preview);
                    image.setText(R.string.bw_link_qr_error);
                });
            }
        });
        return panel;
    }

    private static void shareImage(Activity activity, BattlyWorldsPanel panel, TextView button, Bitmap qr) {
        button.setEnabled(false);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                // Use a unique file for each grant: an older recipient must never see a later room.
                File dir = new File(activity.getCacheDir(), "studio/worlds-invites");
                if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
                File file = File.createTempFile("invite-", ".png", dir);
                Tools.MAIN_HANDLER.postDelayed(file::delete, 60 * 60 * 1000L);
                try (FileOutputStream stream = new FileOutputStream(file)) {
                    if (!qr.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException();
                }
                Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".studio", file);
                Tools.MAIN_HANDLER.post(() -> {
                    button.setEnabled(true);
                    if (!panel.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
                    Intent share = new Intent(Intent.ACTION_SEND).setType("image/png")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    share.setClipData(ClipData.newRawUri("QR", uri));
                    send(activity, share);
                });
            } catch (IOException | RuntimeException e) {
                Tools.MAIN_HANDLER.post(() -> {
                    button.setEnabled(true);
                    if (panel.isShowing()) showError(activity);
                });
            }
        });
    }

    private static void send(Activity activity, Intent intent) {
        try {
            activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.bw_link_share_title)));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            showError(activity);
        }
    }

    private static void showError(Activity activity) {
        Toast.makeText(activity, R.string.bw_link_share_failed, Toast.LENGTH_SHORT).show();
    }
}
