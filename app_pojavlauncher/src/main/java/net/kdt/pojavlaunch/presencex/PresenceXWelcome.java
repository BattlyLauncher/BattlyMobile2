package net.kdt.pojavlaunch.presencex;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;

/** Shown once, inside the existing startup dialog queue. */
public final class PresenceXWelcome {
    private static final String SEEN_KEY = "introduced_v2";
    public static void showIfNeeded(Activity activity, Runnable next) {
        android.content.SharedPreferences prefs = activity.getSharedPreferences("presencex_welcome", 0);
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (prefs.getBoolean(SEEN_KEY, false)) { next.run(); return; }
        boolean installed = activity.getPackageManager().getLaunchIntentForPackage(PresenceX.PACKAGE) != null;
        androidx.appcompat.app.AlertDialog dialog = Tools.createStyledDialogBuilder(activity)
                .setIcon(R.drawable.ic_discord)
                .setTitle(R.string.presencex_intro_title)
                .setMessage(R.string.presencex_intro_body)
                .setCancelable(false)
                .setNegativeButton(R.string.presencex_later, (d, which) ->
                        prefs.edit().putBoolean(SEEN_KEY, true).apply())
                .setPositiveButton(installed ? R.string.presencex_open : R.string.presencex_install, (d, which) -> {
                    prefs.edit().putBoolean(SEEN_KEY, true).apply();
                    Intent intent = activity.getPackageManager().getLaunchIntentForPackage(PresenceX.PACKAGE);
                    if (intent == null) intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://presencex.tecnobros.es"));
                    try { activity.startActivity(intent); }
                    catch (android.content.ActivityNotFoundException ignored) {
                        android.widget.Toast.makeText(activity, R.string.presencex_unavailable, android.widget.Toast.LENGTH_LONG).show();
                    }
                }).create();
        dialog.setOnDismissListener(d -> {
            next.run();
        });
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        Tools.styleDialog(dialog);
        android.widget.TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) {
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24);
            title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
            title.setSingleLine(false);
            title.setMaxLines(4);
            title.setEllipsize(null);
            title.setTextColor(0xFFFFFFFF);
        }
        android.widget.TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            message.setTextColor(0xFFD4DCE5);
            message.setLineSpacing(0, 1.15f);
        }
    }
    private PresenceXWelcome() {}
}
