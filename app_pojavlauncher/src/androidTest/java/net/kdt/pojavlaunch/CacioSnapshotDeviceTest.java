package net.kdt.pojavlaunch;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import static org.junit.Assert.*;

public class CacioSnapshotDeviceTest {
    @Test public void privateSnapshotMatchesApkAndRepairsDamagedCopy() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File directory = Tools.prepareCacioDirectory(context);
        assertTrue(directory.getCanonicalPath().startsWith(context.getNoBackupFilesDir().getCanonicalPath() + File.separator));
        assertFalse(directory.getCanonicalPath().startsWith(context.getCacheDir().getCanonicalPath() + File.separator));
        File agent = null;
        for (File file : directory.listFiles()) {
            try (InputStream input = context.getAssets().open("components/caciocavallo17/" + file.getName())) {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
                assertArrayEquals(bytes.toByteArray(), Files.readAllBytes(file.toPath()));
            }
            if (file.getName().startsWith("cacio-tta-")) agent = file;
        }
        assertNotNull(agent);
        try (FileOutputStream output = new FileOutputStream(agent)) { output.write(0); }
        Tools.prepareCacioDirectory(context);
        assertTrue(net.kdt.pojavlaunch.utils.JavaAgentValidator.isUsable(agent, 25,
                "com/github/caciocavallosilano/cacio/ctc/CTCPreloadAgent.class"));
    }
}
