package net.kdt.pojavlaunch.horizon;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Process;
import android.util.AtomicFile;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

public final class HorizonRuntime {
    public static final String EXTRA_INSTANCE = "battly.horizon.instance";
    public static final String EXTRA_MANAGED = "battly.horizon.managed";
    public static final String EXTRA_CONTROLS = "battly.horizon.controls";
    private static final AtomicBoolean PREPARING = new AtomicBoolean();
    private HorizonRuntime() {}

    public static boolean isHorizon(MinecraftProfile profile) {
        return profile != null && HorizonInstance.LOADER.equals(profile.loaderName);
    }

    public static boolean isAvailable(Context context) {
        if (!BuildConfig.HORIZON_ENABLED || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        boolean supported = false;
        String[] abis = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        for (String abi : abis) supported |= HorizonInstance.supports(abi, Build.VERSION.SDK_INT);
        return supported && new File(context.getApplicationInfo().nativeLibraryDir, "libhorizon_android.so").isFile();
    }

    public static void launch(Activity activity, MinecraftProfile profile, String name) {
        prepare(activity, profile, name, true);
    }

    public static void install(Activity activity, MinecraftProfile profile) {
        prepare(activity, profile, "Steve", false);
    }

    private static void prepare(Activity activity, MinecraftProfile profile, String name, boolean launch) {
        if (!isAvailable(activity) || !HorizonInstance.VERSION.equals(profile.lastVersionId)) {
            Tools.createStyledDialogBuilder(activity).setTitle(R.string.horizon_title)
                    .setMessage(R.string.horizon_unavailable).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        if (!PREPARING.compareAndSet(false, true)) return;
        Context context = activity.getApplicationContext();
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (24 * activity.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView label = new TextView(activity);
        label.setText(R.string.vanilla_install_downloading);
        ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setIndeterminate(true);
        content.addView(label);
        content.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        AlertDialog dialog = Tools.createStyledDialogBuilder(activity).setTitle(R.string.horizon_title)
                .setView(content).setCancelable(false).create();
        dialog.show();
        String id = profile.battlyInstanceId;
        String controls = profile.controlFile;
        PojavApplication.sExecutorService.execute(() -> {
            Throwable failure = null;
            try {
                if (HorizonNative.apiVersion() != 1) throw new java.io.IOException("Incorrect Battly native engine ABI");
                if (launch) net.kdt.pojavlaunch.utils.BattlyControlLayouts.ensureDefault(context);
                File home = HorizonInstance.directory(context.getFilesDir(), id);
                if (!home.isDirectory() && !home.mkdirs()) throw new java.io.IOException("Cannot create Horizon instance");
                AtomicFile tables = new AtomicFile(new File(home, "engine-data.zip"));
                FileOutputStream output = tables.startWrite();
                try (java.io.InputStream input = context.getAssets().open("engine-data.zip")) {
                    byte[] bytes = new byte[65536];
                    int count;
                    while ((count = input.read(bytes)) != -1) output.write(bytes, 0, count);
                    tables.finishWrite(output);
                } catch (Throwable error) {
                    tables.failWrite(output);
                    throw error;
                }
                AtomicFile config = new AtomicFile(new File(home, "battly-launch.json"));
                output = config.startWrite();
                try {
                    JSONObject value = new JSONObject().put("name", name).put("open_gl",
                            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !Process.is64Bit())
                            .put("resolution_percent", Math.round(net.kdt.pojavlaunch.prefs.LauncherPreferences.PREF_SCALE_FACTOR * 100));
                    output.write(value.toString().getBytes(StandardCharsets.UTF_8));
                    config.finishWrite(output);
                } catch (Throwable error) {
                    config.failWrite(output);
                    throw error;
                }
                long[] lastUpdate = {0};
                String error = HorizonNative.prepare(home.getAbsolutePath(), (stage, done, total) -> {
                    long now = android.os.SystemClock.uptimeMillis();
                    synchronized (lastUpdate) {
                        if (now - lastUpdate[0] < 100) return;
                        lastUpdate[0] = now;
                    }
                    activity.runOnUiThread(() -> {
                        if (!dialog.isShowing()) return;
                        bar.setIndeterminate(total <= 0);
                        if (total > 0) bar.setProgress((int) Math.min(1000, done * 1000.0 / total));
                        label.setText(activity.getString(R.string.vanilla_install_downloading)
                                + (total > 0 ? "\n" + done + " / " + total : ""));
                    });
                });
                if (error != null) throw new java.io.IOException(error);
            } catch (Throwable error) { failure = error; }
            Throwable result = failure;
            activity.runOnUiThread(() -> {
                PREPARING.set(false);
                if (!activity.isDestroyed()) dialog.dismiss();
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (result != null) { Tools.showError(activity, result); return; }
                if (launch) activity.startActivity(new Intent(activity, dev.horizon.android.HorizonActivity.class)
                        .putExtra(EXTRA_INSTANCE, id).putExtra(EXTRA_CONTROLS, controls).putExtra(EXTRA_MANAGED, true));
            });
        });
    }
}
