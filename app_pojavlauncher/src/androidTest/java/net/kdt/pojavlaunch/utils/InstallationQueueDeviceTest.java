package net.kdt.pojavlaunch.utils;

import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import androidx.test.platform.app.InstrumentationRegistry;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.TransferProgress;

import org.junit.Test;

import static org.junit.Assert.*;

public class InstallationQueueDeviceTest {
    private static final String GAME = "qa_game";
    private static final String MODS = "qa_mods";
    private static final int MB = 1000000;

    @Test public void showsTransfersWithoutDuplicatingRowsAndClearsCompletedTasks() {
        Instrumentation test = InstrumentationRegistry.getInstrumentation();
        LauncherActivity activity = (LauncherActivity) test.startActivitySync(
                new Intent(test.getTargetContext(), LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ProgressLayout queue = activity.findViewById(R.id.progress_layout);
        LinearLayout rows = queue.findViewById(R.id.progress_linear_layout);
        try {
            test.runOnMainSync(() -> {
                queue.observe(GAME);
                queue.observe(MODS);
                queue.setExpanded(false);
            });
            TransferProgress.Meter meter = new TransferProgress.Meter();
            ProgressKeeper.submitTransfer(GAME, meter.sample(145 * MB, 250 * MB, 145 * MB, 16, "client.jar"),
                    R.string.download_queue_game, "1.21.11", 147, 163);
            ProgressKeeper.submitTransfer(MODS, new TransferProgress.Meter().sample(34 * MB, 100 * MB),
                    R.string.download_queue_content, "Fabulously Optimized");
            test.waitForIdleSync();
            test.runOnMainSync(() -> {
                assertTrue(queue.isShown());
                ProgressBar bar = queue.findViewById(R.id.progress_generic_progressbar);
                assertEquals(58, bar.getProgress());
                assertTrue(queue.findViewById(R.id.progress_summary).performClick());
            });
            test.waitForIdleSync();
            test.runOnMainSync(() -> {
                assertTrue(rows.isShown());
                assertEquals(2, rows.getChildCount());
                assertTrue(rows.getChildAt(0).findViewById(R.id.progress_task_pending).isShown());
                assertEquals(View.GONE, rows.getChildAt(1).findViewById(R.id.progress_task_pending).getVisibility());
                ProgressLayout.clearProgress(GAME);
                ProgressLayout.setProgress(MODS, 0, R.string.modloader_installing);
            });
            test.waitForIdleSync();
            test.runOnMainSync(() -> {
                assertEquals(1, rows.getChildCount());
                assertFalse(rows.findViewById(R.id.progress_task_percent).isShown());
                assertFalse(rows.findViewById(R.id.progress_task_pending).isShown());
                ProgressLayout.clearProgress(MODS);
            });
            test.waitForIdleSync();
            test.runOnMainSync(() -> assertFalse(queue.isShown()));
        } finally {
            ProgressLayout.clearProgress(GAME);
            ProgressLayout.clearProgress(MODS);
            test.runOnMainSync(activity::finish);
        }
    }
}
