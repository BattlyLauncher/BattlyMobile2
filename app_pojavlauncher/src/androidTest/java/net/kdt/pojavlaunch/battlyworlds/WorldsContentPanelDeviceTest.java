package net.kdt.pojavlaunch.battlyworlds;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.JsonParser;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.VoiceChatProbeActivity;
import net.kdt.pojavlaunch.utils.BattlyBackgrounds;

import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class WorldsContentPanelDeviceTest {
    private final Instrumentation test = InstrumentationRegistry.getInstrumentation();

    // Only the catalog and logo requests are live. No account, room, game, or artifact download.
    private static WorldsContent fixture() throws Exception {
        String json = "{sharedContent:{version:1,id:'12626ace-cc47-439b-9aed-63c5c6e4db51',files:["
                + "{kind:'mod',name:'sodium-fabric-0.5.13+mc1.20.1.jar',size:971552,provider:'modrinth',"
                + "url:'https://cdn.modrinth.com/data/AANobbMI/versions/OihdIimA/sodium-fabric-0.5.13%2Bmc1.20.1.jar',"
                + "sha256:'688c26029ce69f0b1f7cf936866656ca6723228ac46c4aef5b5f793b1e6abd22',"
                + "digest:'81c64f9c2d3402dfa43ee54d8f5a054f5243bfb08984e3addcab9fe885073c79c43c1c8c41e8f30b625d26a656f82a8e5f370bbbbf222ff1c08f4b324edb7ea4'},"
                + "{kind:'mod',name:'Searchables-fabric-1.20.1-1.0.3.jar',size:80283,"
                + "provider:'curseforge',url:'https://edge.forgecdn.net/files/5284/14/Searchables-fabric-1.20.1-1.0.3.jar',"
                + "sha256:'d377ecc4e4217705d162164ea8834f71f8f91881016edb941f6d455f77adde09',"
                + "digest:'3fe28bfd8de8f13adeefb4dd5c9a8f97b233a0a1'},"
                + "{kind:'pack',name:'Faithful 32x - 1.20.1.zip',size:11088963,enabled:true,provider:'modrinth',"
                + "url:'https://cdn.modrinth.com/data/w0TnApzs/versions/VgTWEXF2/Faithful%2032x%20-%201.20.1.zip',"
                + "sha256:'1d97e2e2d2a13e883fec748893055b2ae14bed20d0f704f9282270805c44e412',"
                + "digest:'924fa489a4e5877541e28bd51ef1839fca887e7deab5857ca3d6c18dd831b684918556b28072516f29f22039374043e6de4eefa697bc3979d3c568d090fd5862'}]}}";
        return WorldsContent.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test public void legacyCatalogIdsAndDigest() throws Exception {
        WorldsContent content = fixture();
        assertEquals("AANobbMI", WorldsCatalog.modrinthId(content.files.get(0)));
        WorldsContent.Artifact file = content.files.get(1);
        assertEquals(5284014, WorldsCatalog.forgeFileId(file));
        JSONObject result = new JSONObject("{gameId:432,fileLength:80283,hashes:[{algo:1,value:'"
                + file.digest + "'}]}");
        assertTrue(WorldsCatalog.matches(file, result));
        result.getJSONArray("hashes").getJSONObject(0).put("value", "wrong");
        assertFalse(WorldsCatalog.matches(file, result));
    }

    @Test public void preview() throws Exception {
        WorldsContent content = fixture();
        AtomicBoolean joined = new AtomicBoolean();
        WorldsContentPanel[] opened = new WorldsContentPanel[1];
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> opened[0] = WorldsContentPanel.guest(activity, content,
                    "Fabric 1.20.1", () -> joined.set(true)));
            WorldsContentPanel screen = opened[0];
            try {
                boolean screenshots = "true".equals(InstrumentationRegistry.getArguments().getString("worldsScreenshots"));
                if (screenshots) SystemClock.sleep(5000);
                capture("worlds-inventory");
                scenario.onActivity(activity -> {
                    assertTrue(screen.panel.isShowing());
                    assertEquals(3, screen.getCount());
                    assertSame(content.files.get(1), screen.getItem(1));
                    screen.list.setSelectionFromTop(screen.list.getHeaderViewsCount(), 0);
                });
                test.waitForIdleSync();
                capture("worlds-rows");
                for (int i = 0; i < content.files.size(); i++) {
                    int index = i;
                    scenario.onActivity(activity -> screen.list.setSelectionFromTop(
                            screen.list.getHeaderViewsCount() + index, 0));
                    test.waitForIdleSync();
                    int[] center = new int[2];
                    scenario.onActivity(activity -> {
                        ListView list = screen.list;
                        int position = list.getHeaderViewsCount() + index;
                        View row = list.getChildAt(position - list.getFirstVisiblePosition());
                        assertNotNull(row);
                        row.getLocationOnScreen(center);
                        center[0] += row.getWidth() / 2;
                        center[1] += row.getHeight() / 2;
                    });
                    long start = SystemClock.uptimeMillis();
                    for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
                        MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, center[0], center[1], 0);
                        test.sendPointerSync(event);
                        event.recycle();
                    }
                    SystemClock.sleep(350);
                    scenario.onActivity(activity -> {
                        assertNotNull(screen.detail);
                        assertTrue(screen.detail.isShowing());
                        java.util.ArrayList<View> found = new java.util.ArrayList<>();
                        screen.detail.body.findViewsWithText(found, content.files.get(index).name, View.FIND_VIEWS_WITH_TEXT);
                        assertFalse(found.isEmpty());
                    });
                    if (index == 0) capture("worlds-detail");
                    scenario.onActivity(activity -> screen.detail.dismiss());
                    test.waitForIdleSync();
                }
                assertFalse(joined.get());
            } finally {
                scenario.onActivity(activity -> {
                    if (screen.detail != null) screen.detail.dismiss();
                    screen.panel.dismiss();
                });
            }
        }
    }

    @Test
    public void joinsAreCompactDeduplicatedAndDismissible() throws Exception {
        try (ActivityScenario<VoiceChatProbeActivity> scenario = ActivityScenario.launch(VoiceChatProbeActivity.class)) {
            scenario.onActivity(activity -> {
                ImageView scene = new ImageView(activity);
                scene.setScaleType(ImageView.ScaleType.CENTER_CROP);
                activity.setContentView(scene);
                androidx.core.view.WindowCompat.getInsetsController(activity.getWindow(), scene)
                        .hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                BattlyBackgrounds.applySelectedBackground(activity, scene);
            });
            test.waitForIdleSync();
            scenario.onActivity(activity -> BattlyWorldsPresenceOverlay.showJoined(activity, "Jugador_24"));
            SystemClock.sleep(400);
            capture("worlds-join");
            scenario.onActivity(activity -> {
                View root = activity.getWindow().getDecorView();
                LinearLayout stack = root.findViewById(R.id.worlds_join_stack);
                assertEquals(1, stack.getChildCount());
                assertTrue(stack.getWidth() > 0);
                assertTrue(stack.getRight() < root.getWidth() / 2);
                androidx.core.view.WindowInsetsCompat insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
                if (insets != null) {
                    assertTrue(stack.getTop() >= insets.getInsetsIgnoringVisibility(
                            androidx.core.view.WindowInsetsCompat.Type.statusBars()).top);
                }
                TextView name = stack.findViewById(R.id.worlds_join_name);
                assertEquals("Jugador_24", name.getText().toString());
                assertEquals(0, name.getLayout().getEllipsisCount(0));
                assertNotNull(((ImageView) stack.findViewById(R.id.worlds_join_face)).getDrawable());
                BattlyWorldsPresenceOverlay.showJoined(activity, "Jugador_24");
                assertEquals(1, stack.getChildCount());
                BattlyWorldsPresenceOverlay.showJoined(activity, "Segundo");
                BattlyWorldsPresenceOverlay.showJoined(activity, "Tercero");
                assertEquals(2, stack.getChildCount());
                stack.getChildAt(0).findViewById(R.id.worlds_join_close).performClick();
            });
            SystemClock.sleep(400);
            scenario.onActivity(activity -> {
                LinearLayout stack = activity.getWindow().getDecorView().findViewById(R.id.worlds_join_stack);
                assertEquals(1, stack.getChildCount());
                assertEquals("Segundo", ((TextView) stack.findViewById(R.id.worlds_join_name)).getText().toString());
            });
        }
    }

    private void capture(String name) throws Exception {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("worldsScreenshots"))) return;
        test.waitForIdleSync();
        Bitmap image = test.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        File file = new File(test.getTargetContext().getExternalFilesDir(null), name + ".png");
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            image.recycle();
        }
    }
}
