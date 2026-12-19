package net.kdt.pojavlaunch.fragments;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import org.json.JSONArray;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

/** A single local skinview3d scene per open wardrobe or friend profile. */
public final class WardrobePreview extends FrameLayout {
    private final ImageView fallback;
    private final ImageButton rotate;
    private WebView web;
    private boolean ready;
    private boolean rear;
    private String pending;

    public WardrobePreview(Context context, AttributeSet attrs) {
        super(context, attrs);
        setBackgroundResource(R.drawable.bg_battly_popup);
        setClipToOutline(true);
        ImageView scene = new ImageView(context);
        scene.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.setAlpha(.56f);
        scene.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(scene, -1, -1);
        Glide.with(context).load(R.drawable.bg_battly_custom_04).into(scene);

        fallback = new ImageView(context);
        fallback.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fallback.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(fallback, -1, -1);

        rotate = new ImageButton(context);
        rotate.setContentDescription(context.getString(R.string.home_pose_turn));
        rotate.setImageDrawable(LauncherUi.icon(context, R.drawable.bui_rotate_ccw, 18, LauncherUi.MINT));
        rotate.setBackground(LauncherUi.shape(context, 0xff10191f, 0x29ffffff, 6));
        rotate.setOnClickListener(v -> turn(!rear));
        LauncherMotion.press(rotate);
        int size = dp(context, 38);
        LayoutParams params = new LayoutParams(size, size, Gravity.BOTTOM | Gravity.START);
        params.setMarginStart(dp(context, 8));
        params.bottomMargin = dp(context, 8);
        addView(rotate, params);
        rotate.setVisibility(GONE);
    }

    void fallback(Bitmap face) {
        pending = null;
        if (web != null) {
            web.evaluateJavascript("pauseModel(true)", null);
            web.setVisibility(GONE);
        }
        rotate.setVisibility(GONE);
        fallback.setVisibility(VISIBLE);
        if (face == null) {
            Glide.with(getContext()).load(R.drawable.bui_skins).into(fallback);
        } else {
            Glide.with(getContext()).clear(fallback);
            fallback.setImageBitmap(face);
        }
    }

    void show(String skin, String cape, Boolean slim, boolean back) {
        if (skin == null && cape == null) {
            fallback(null);
            return;
        }
        rear = back;
        String model = slim == null ? "auto-detect" : slim ? "slim" : "default";
        pending = new JSONArray().put(skin).put(cape).put(model).put(back)
                .put(getResources().getString(R.string.battly_skins_3d_loading))
                .put(getResources().getString(R.string.battly_skins_3d_error)).toString();
        if (web == null) createViewer();
        web.setVisibility(VISIBLE);
        fallback.setVisibility(GONE);
        rotate.setVisibility(VISIBLE);
        render();
    }

    void turn(boolean back) {
        rear = back;
        if (ready) web.evaluateJavascript("orient(" + rear + ")", null);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void createViewer() {
        web = new WebView(getContext());
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setContentDescription(getResources().getString(R.string.battly_skins_3d_hint));
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                if (web != view) return;
                ready = true;
                render();
            }
        });
        addView(web, indexOfChild(rotate), new LayoutParams(-1, -1));
        web.loadUrl("file:///android_asset/skinview3d/wardrobe.html");
    }

    private void render() {
        if (!ready || pending == null) return;
        web.evaluateJavascript("pauseModel(" + (getWindowVisibility() != VISIBLE)
                + ");dress.apply(null," + pending + ");orient(" + rear + ")", null);
        pending = null;
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (ready && web.getVisibility() == VISIBLE) {
            web.evaluateJavascript("pauseModel(" + (visibility != VISIBLE) + ")", null);
        }
    }

    void release() {
        ready = false;
        pending = null;
        if (web == null) return;
        removeView(web);
        web.destroy();
        web = null;
    }
}
