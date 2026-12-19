package net.kdt.pojavlaunch.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.BitmapShader;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.opengl.Matrix;
import android.util.AttributeSet;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;

import net.kdt.pojavlaunch.R;

import java.util.Arrays;

/** Orthographic portrait of the skinview3d rig. No GL surface or idle render loop. */
public final class SkinPortrait extends View {
    private final Paint pixels = new Paint();
    private final Paint fade = new Paint();
    private final float[] transform = new float[16];
    private final android.graphics.Matrix mapping = new android.graphics.Matrix();
    private final Face[] faces = new Face[48];
    private final float[] angles = new float[5];
    private final float[] plane = new float[6];
    private final LightingColorFilter[] tones = new LightingColorFilter[32];
    private ValueAnimator motion;
    private ValueAnimator gesture;
    private float yaw, pitch, wave;
    private Bitmap texture;
    private float[][][] model;
    private boolean slim;
    private Drawable item;
    private float handX, handY;
    private float min, max, top;
    private int faceCount, itemPart;
    static final int BODY = 1, HEAD = 2, RIGHT_ARM = 4, LEFT_ARM = 8;
    static final int ALL = BODY | HEAD | RIGHT_ARM | LEFT_ARM;
    private Expression expression = Expression.ORIGINAL;
    private final Paint detail = new Paint();

    public enum Expression { ORIGINAL, SMILE, SURPRISE, HEARTS }

    public SkinPortrait(Context context, AttributeSet attrs) {
        super(context, attrs);
        for (int i = 0; i < faces.length; i++) faces[i] = new Face();
        for (int i = 0; i < tones.length; i++) {
            int intensity = 162 + 3 * i;
            tones[i] = new LightingColorFilter(0xff000000 | intensity * 0x010101, 0);
        }
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
    }

    public void setSkin(Bitmap bitmap, boolean slim, float[][][] rig) {
        this.texture = bitmap;
        BitmapShader sampler = bitmap == null ? null :
                new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (sampler != null && android.os.Build.VERSION.SDK_INT >= 33)
            sampler.setFilterMode(BitmapShader.FILTER_MODE_NEAREST);
        pixels.setShader(sampler);
        this.slim = slim;
        model = rig;
        invalidate();
    }

    public void copySkin(SkinPortrait source) {
        setSkin(source.texture, source.slim, source.model);
    }

    void guestSkin(Bitmap skin, boolean thin, SkinPortrait source) {
        setSkin(skin, thin, source.model);
    }

    void setItem(int resource) {
        item = resource == 0 ? null : AppCompatResources.getDrawable(getContext(), resource).mutate();
        if (item != null) item.setBounds(-64, -64, 64, 64);
    }

    void setExpression(Expression value) {
        expression = value;
    }

    private boolean canMove() {
        return isShown() && Boolean.TRUE.equals(getRootView().getTag(R.id.bui_motion_enabled));
    }

    // Transient offsets never become part of the editor draft or the exported pose.
    public void react(boolean greeting) {
        rest(false);
        if (!canMove()) return;
        gesture = greeting ? ValueAnimator.ofFloat(0, 1, .77f, 1, 0) : ValueAnimator.ofFloat(0, 1, 0);
        gesture.setDuration(greeting ? 940 : 360);
        gesture.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            wave = greeting ? t : 0;
            yaw = (greeting ? 9 : -12) * t;
            pitch = (greeting ? -6 : 13) * t;
            invalidate();
        });
        gesture.start();
    }

    public void lookAt(float x, float y) {
        if (!canMove()) return;
        if (gesture != null) gesture.cancel();
        wave = 0;
        yaw = Math.max(-35, Math.min(35, (x - .5f) * 70 - angles[0] * .64f));
        pitch = Math.max(-17, Math.min(22, (y - .3f) * 46));
        invalidate();
    }

    public void rest(boolean animate) {
        if (gesture != null) gesture.cancel();
        if (animate && canMove()) {
            float fromX = yaw, fromY = pitch, fromWave = wave;
            gesture = ValueAnimator.ofFloat(1, 0).setDuration(180);
            gesture.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                yaw = t * fromX;
                pitch = t * fromY;
                wave = t * fromWave;
                invalidate();
            });
            gesture.start();
        } else {
            yaw = pitch = wave = 0;
            invalidate();
        }
    }

    public void pose(int[] target, boolean animate) {
        if (motion != null) motion.cancel();
        if (!animate || !canMove()) {
            for (int i = 0; i < angles.length; i++) angles[i] = target[i];
            invalidate();
            return;
        }
        float[] start = angles.clone();
        motion = ValueAnimator.ofFloat(0, 1).setDuration(320);
        motion.addUpdateListener(a -> {
            float t = a.getAnimatedFraction();
            for (int i = 0; i < angles.length; i++) angles[i] = start[i] + (target[i] - start[i]) * t;
            invalidate();
        });
        motion.start();
    }

    @Override protected void onDetachedFromWindow() {
        if (motion != null) motion.cancel();
        rest(false);
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (h > 0) fade.setShader(new LinearGradient(0, h * .84f, 0, h, 0xffffffff, 0, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas canvas) {
        drawPortrait(canvas, getWidth(), getHeight(), true);
    }

    /** The photo studio uses the same rig and pixel sampling, without the Home fade. */
    void drawPortrait(Canvas canvas, int width, int height, boolean blend) {
        if (texture == null || model == null) return;
        project(9, RIGHT_ARM);
        float base = item == null ? 8 : Math.max(8, handY + 3.2f);
        float scale = Math.min(width / (max - min + 1), height / (top + base));
        float bottom = Math.min(10.6f, height / scale - top - .5f);
        if (item != null) bottom = Math.max(bottom, handY + 2.6f);
        // Limit the offscreen layer to the portrait; blend the chest into the Home artwork.
        int layer = blend ? canvas.saveLayer(0, 0, width, height, null) : 0;
        canvas.save();
        canvas.translate((width - (min + max) * scale) / 2, height - bottom * scale);
        canvas.scale(scale, scale);
        drawParts(canvas, ALL);
        canvas.restore();
        if (blend) {
            canvas.drawRect(0, 0, width, height, fade);
            canvas.restoreToCount(layer);
        }
    }

    // Studio places both rigs in the same coordinate system, centred at the neck.
    float project(float elevation, int hand) {
        faceCount = 0;
        min = -7;
        max = 7;
        top = 9;
        itemPart = hand;
        if (texture == null || model == null) return top;
        for (int part = 0; part < 4; part++) {
            float[][] mesh = model[slim && part >= 2 ? part + 2 : part];
            Matrix.setRotateM(transform, 0, elevation, 1, 0, 0);
            Matrix.rotateM(transform, 0, angles[0], 0, 1, 0);
            Matrix.translateM(transform, 0, mesh[0][0], mesh[0][1], mesh[0][2]);
            if (part == 1) {
                Matrix.rotateM(transform, 0, -angles[0] * .36f + yaw, 0, 1, 0);
                Matrix.rotateM(transform, 0, angles[1], 0, 0, 1);
                Matrix.rotateM(transform, 0, -5 + pitch, 1, 0, 0);
            } else if (part >= 2) {
                float left = angles[3] + wave * (148 - angles[3]);
                Matrix.rotateM(transform, 0, part == 2 ? -angles[2] : left, 0, 0, 1);
                float reach = angles[4] * Math.min(1f, (150 - angles[2]) / 95f);
                boolean holding = (1 << part) == hand && item != null;
                if (part == 3) reach = 7;
                if (holding && angles[part] < 65) reach = Math.max(60, reach);
                Matrix.rotateM(transform, 0, -reach, 1, 0, 0);
                if (holding) {
                    // Project the palm with the sleeve, keeping the whole item inside the frame.
                    float x = (slim ? .5f : 1) * (part == 2 ? -1 : 1);
                    handX = transform[0] * x - transform[4] * 8 + transform[12];
                    handY = -(transform[1] * x - transform[5] * 8 + transform[13]);
                    min = Math.min(min, handX - 2.6f);
                    max = Math.max(max, handX + 2.6f);
                    top = Math.max(top, 2.6f - handY);
                }
            }
            // Keep each sleeve together and its overlay above its base, even when reaching forward.
            float jointDepth = part == 1 ? 2 : 0;
            if (part >= 2) {
                float armCenterZ = transform[14] - 4 * transform[6];
                jointDepth = armCenterZ > 5 ? 3 : armCenterZ > 0 ? 1 : -1;
            }
            for (int i = 1; i < mesh.length; i++) {
                Face face = faces[faceCount];
                if (!face.project(mesh[i], transform, texture.getWidth() / 64)) continue;
                face.part = 1 << part;
                face.front = part == 1 && mesh[i][9] == 40 && mesh[i][10] == 8;
                face.depth = jointDepth * 100 + (i > 6 ? 50 : 0) + face.depth;
                faceCount++;
                for (int j = 0; j < 8; j += 2) {
                    min = Math.min(min, face.xy[j]);
                    max = Math.max(max, face.xy[j]);
                    top = Math.max(top, -face.xy[j + 1]);
                }
            }
        }
        Arrays.sort(faces, 0, faceCount);
        return top;
    }

    void drawParts(Canvas canvas, int parts) {
        for (int i = 0; i < faceCount; i++) {
            Face face = faces[i];
            if ((face.part & parts) == 0) continue;
            RectF uv = face.uv;
            plane[0] = plane[4] = uv.left;
            plane[1] = plane[3] = uv.top;
            plane[2] = uv.right;
            plane[5] = uv.bottom;
            if (!mapping.setPolyToPoly(plane, 0, face.xy, 0, 3)) continue;
            canvas.save();
            canvas.concat(mapping);
            pixels.setColorFilter(tones[face.tone]);
            canvas.drawRect(uv, pixels);
            if (face.front && expression != Expression.ORIGINAL) drawExpression(canvas, uv);
            canvas.restore();
        }
        if (faceCount > 0 && item != null && (parts & itemPart) != 0) {
            canvas.save();
            canvas.translate(handX, handY);
            canvas.scale(5f / 128, 5f / 128);
            item.draw(canvas);
            canvas.restore();
        }
    }

    private void drawExpression(Canvas canvas, RectF uv) {
        // Work in the outer face's 8x8 UV space, independent of the texture resolution.
        canvas.translate(uv.left, uv.top);
        canvas.scale(uv.width() / 8, uv.height() / 8);
        detail.setColor(0xff381d2d);
        if (expression == Expression.SURPRISE) {
            canvas.drawRect(3.2f, 5.4f, 4.8f, 7.3f, detail);
            detail.setColor(0xffff8585);
            canvas.drawRect(3.55f, 6.6f, 4.45f, 7, detail);
        } else if (expression == Expression.SMILE) {
            canvas.drawRect(2.5f, 5.7f, 5.5f, 6.6f, detail);
            canvas.drawRect(3, 6.6f, 5, 7, detail);
            detail.setColor(0xffffffff);
            canvas.drawRect(3, 5.8f, 5, 6.2f, detail);
        } else {
            for (float x = 1; x <= 5; x += 4) {
                detail.setColor(0xfff12e57);
                canvas.drawRect(x, 3.6f, x + 1, 4, detail);
                canvas.drawRect(x + 1.4f, 3.6f, x + 2.4f, 4, detail);
                canvas.drawRect(x, 4, x + 2.4f, 4.8f, detail);
                canvas.drawRect(x + .4f, 4.8f, x + 2, 5.2f, detail);
                canvas.drawRect(x + .8f, 5.2f, x + 1.6f, 5.6f, detail);
                detail.setColor(0xffffc5ce);
                canvas.drawRect(x + .4f, 4, x + .8f, 4.4f, detail);
            }
        }
    }

    private static final class Face implements Comparable<Face> {
        final RectF uv = new RectF();
        final float[] xy = new float[8];
        float depth;
        int tone, part;
        boolean front;

        // Each exported quad is three XYZ corners plus its two opposite UVs in skin pixels.
        boolean project(float[] data, float[] m, int unit) {
            depth = 0;
            for (int i = 0; i < 3; i++) {
                float x = data[i * 3], y = data[i * 3 + 1], z = data[i * 3 + 2];
                xy[i * 2] = m[0]*x + m[4]*y + m[8]*z + m[12];
                xy[i * 2 + 1] = -(m[1]*x + m[5]*y + m[9]*z + m[13]);
                if (i > 0) depth += m[2]*x + m[6]*y + m[10]*z + m[14];
            }
            float dx = xy[2] - xy[0], dy = xy[3] - xy[1];
            float ex = xy[4] - xy[0], ey = xy[5] - xy[1];
            float area = dx * ey - dy * ex;
            if (area < .001f) return false;
            xy[6] = xy[2] + ex;
            xy[7] = xy[3] + ey;
            float facing = area / Math.abs((data[12]-data[10]) * (data[11]-data[9]));
            tone = Math.min(31, Math.round(32 * facing));
            int y1 = (int) data[10] * unit, y2 = (int) data[12] * unit;
            if (y1 > y2) {
                xy[0] = xy[4]; xy[1] = xy[5];
                xy[2] = xy[6]; xy[3] = xy[7];
                xy[4] -= ex; xy[5] -= ey;
            }
            uv.set(data[9] * unit, Math.min(y1, y2), data[11] * unit, Math.max(y1, y2));
            // Keep the edge samples inside the face, away from neighbouring atlas texels.
            uv.inset(.04f * unit, .04f * unit);
            return true;
        }

        @Override public int compareTo(Face other) {
            return Float.compare(depth, other.depth);
        }
    }
}
