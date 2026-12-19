package net.kdt.pojavlaunch.utils;

import android.util.SparseIntArray;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.nio.ByteBuffer;
import top.fifthlight.touchcontroller.proxy.client.LauncherProxyClient;
import top.fifthlight.touchcontroller.proxy.client.MessageTransport;
import static org.junit.Assert.*;

public class TouchControllerDeviceTest {
    @Test public void liftingOneFingerRemovesItsAndroidIdAndPreservesOtherFingers() throws Exception {
        java.lang.reflect.Field field = TouchControllerUtils.class.getDeclaredField("pointerIdMap");
        field.setAccessible(true);
        SparseIntArray pointers = (SparseIntArray)field.get(null);
        LauncherProxyClient previous = TouchControllerUtils.proxyClient;
        LauncherProxyClient client = new LauncherProxyClient(new MessageTransport() {
            public void send(ByteBuffer data) { }
            public boolean receive(ByteBuffer data) { return false; }
            public void close() { }
        });
        try {
            TouchControllerUtils.proxyClient = client;
            pointers.clear();
            View view = new View(InstrumentationRegistry.getInstrumentation().getTargetContext());
            view.layout(0, 0, 100, 100);
            dispatch(view, MotionEvent.ACTION_DOWN, 7);
            dispatch(view, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), 7, 13);
            int second = pointers.get(13);
            assertTrue(second > 0);
            dispatch(view, MotionEvent.ACTION_POINTER_UP, 7, 13);
            assertEquals(-1, pointers.indexOfKey(7));
            assertEquals(second, pointers.get(13));
            dispatch(view, MotionEvent.ACTION_CANCEL, 13);
            assertEquals(0, pointers.size());
        } finally {
            pointers.clear();
            client.close();
            TouchControllerUtils.proxyClient = previous;
        }
    }

    private static void dispatch(View view, int action, int... ids) {
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = ids[i];
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = 20;
            coords[i].y = 40;
        }
        MotionEvent event = MotionEvent.obtain(1, 2, action, ids.length, properties, coords,
                0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        try { TouchControllerUtils.processTouchEvent(event, view); }
        finally { event.recycle(); }
    }
}
