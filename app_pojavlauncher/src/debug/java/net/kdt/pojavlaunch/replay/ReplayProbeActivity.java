package net.kdt.pojavlaunch.replay;

import android.app.Activity;
import android.os.Bundle;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;

public final class ReplayProbeActivity extends Activity {
    View source;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        source = getIntent().getBooleanExtra("texture", false) ? new TextureView(this) : new SurfaceView(this);
        setContentView(source);
    }
}
