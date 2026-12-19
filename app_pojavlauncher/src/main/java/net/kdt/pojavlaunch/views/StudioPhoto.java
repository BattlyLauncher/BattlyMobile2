package net.kdt.pojavlaunch.views;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.LightingColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.res.ResourcesCompat;

import net.kdt.pojavlaunch.R;

import static net.kdt.pojavlaunch.views.SkinPortrait.ALL;
import static net.kdt.pojavlaunch.views.SkinPortrait.BODY;
import static net.kdt.pojavlaunch.views.SkinPortrait.HEAD;
import static net.kdt.pojavlaunch.views.SkinPortrait.LEFT_ARM;
import static net.kdt.pojavlaunch.views.SkinPortrait.RIGHT_ARM;

/** Preview and PNG share the same composition in output pixels. */
public final class StudioPhoto extends View {
    private final SkinPortrait subject;
    private SkinPortrait guest;
    private final Paint light = new Paint();
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF crop = new RectF();
    private final Drawable logo;
    private Bitmap landscape;
    private String name;
    private int widthPx = 1080;
    private int heightPx = 1080;
    private float zoom = 1;
    private int distance = Shot.FREE.distance;
    private Shot shot = Shot.FREE;
    private int[] ownPose, friendPose;

    public enum Shot {
        FREE(100, 42, null, null),
        BUDDIES(115, 0, new int[]{6, -5, 12, 94, 18}, new int[]{-6, 5, 86, 12, 5}),
        HIGH_FIVE(100, 81, new int[]{8, -7, 14, 146, 12}, new int[]{-8, 7, 146, 14, 6}),
        SELFIE(135, 5, new int[]{-18, -6, 8, 91, 82}, new int[]{-12, 6, 8, 147, 6});

        public final int zoom, distance;
        private final int[] left, right;

        Shot(int zoom, int distance, int[] left, int[] right) {
            this.zoom = zoom;
            this.distance = distance;
            this.left = left;
            this.right = right;
        }
    }

    private static final int[] SOLO_SELFIE = {-24, -9, 10, 13, 82};

    public enum Light {
        NATURAL(0xffffff, 0), SUNSET(0xffc690, 0x210b04),
        MOON(0x7796d6, 0x051333), MINT(0x89e2cd, 0x07231b);

        final int multiply, add;
        Light(int multiply, int add) {
            this.multiply = multiply;
            this.add = add;
        }
    }

    public StudioPhoto(Context context, AttributeSet attrs) {
        super(context, attrs);
        subject = new SkinPortrait(context, null);
        logo = AppCompatResources.getDrawable(context, R.drawable.logo).mutate();
        text.setTypeface(ResourcesCompat.getFont(context, R.font.poppins_bold));
    }

    public void setPose(SkinPortrait source, int[] pose) {
        subject.copySkin(source);
        ownPose = pose.clone();
        applyPoses();
    }

    public void setGuest(Bitmap skin, boolean slim, int[] pose) {
        guest = new SkinPortrait(getContext(), null);
        guest.guestSkin(skin, slim, subject);
        setGuestPose(pose);
    }

    public void clearGuest() {
        guest = null;
        friendPose = null;
        setShot(Shot.FREE);
    }

    public void setGuestPose(int[] pose) {
        friendPose = pose.clone();
        applyPoses();
    }

    public void setShot(Shot value) {
        shot = value;
        zoom = value.zoom / 100f;
        distance = value.distance;
        applyPoses();
    }

    private void applyPoses() {
        int[] pose = shot == Shot.FREE ? ownPose : shot.left;
        if (guest == null && shot == Shot.SELFIE) pose = SOLO_SELFIE;
        if (pose != null) subject.pose(pose, false);
        if (guest != null) guest.pose(shot == Shot.FREE ? friendPose : shot.right, false);
        invalidate();
    }

    public void setDistance(int percent) {
        distance = Math.max(0, Math.min(100, percent));
        invalidate();
    }

    public void setItem(boolean friend, int drawable) {
        (friend ? guest : subject).setItem(drawable);
        invalidate();
    }

    public void setExpression(boolean friend, SkinPortrait.Expression expression) {
        (friend ? guest : subject).setExpression(expression);
        invalidate();
    }

    public void setLight(Light value) {
        light.setColorFilter(value == Light.NATURAL ? null :
                new LightingColorFilter(value.multiply, value.add));
        invalidate();
    }

    public void setFormat(int width, int height) {
        widthPx = width;
        heightPx = height;
        invalidate();
    }

    public void setScene(Bitmap bitmap) {
        landscape = bitmap;
        invalidate();
    }

    public void setName(String name) {
        this.name = name;
        invalidate();
    }

    public void setZoom(float factor) {
        zoom = factor;
        invalidate();
    }

    public Bitmap snapshot() {
        Bitmap png = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888);
        compose(new Canvas(png));
        return png;
    }

    @Override protected void onDraw(Canvas canvas) {
        float fit = Math.min(getWidth() / (float) widthPx, getHeight() / (float) heightPx);
        canvas.save();
        canvas.translate((getWidth() - widthPx * fit) / 2, (getHeight() - heightPx * fit) / 2);
        canvas.scale(fit, fit);
        canvas.clipRect(0, 0, widthPx, heightPx);
        if (landscape == null) {
            // Transparency is indicated in the preview only.
            canvas.drawColor(0xff48515a);
            image.setColor(0xff37414a);
            for (int y = 0; y < heightPx; y += 60) {
                for (int x = y % 120; x < widthPx; x += 120)
                    canvas.drawRect(x, y, x + 60, y + 60, image);
            }
        }
        compose(canvas);
        canvas.restore();
    }

    private void compose(Canvas canvas) {
        int w = widthPx, h = heightPx;
        boolean wide = guest == null && shot == Shot.FREE && w > h && name != null;
        int layer = light.getColorFilter() == null ? 0 : canvas.saveLayer(0, 0, w, h, light);
        if (landscape != null) {
            float scale = Math.max(w / (float) landscape.getWidth(), h / (float) landscape.getHeight());
            float x = (w - landscape.getWidth() * scale) / 2;
            float y = (h - landscape.getHeight() * scale) / 2;
            crop.set(x, y, w - x, h - y);
            canvas.drawBitmap(landscape, null, crop, image);
        }
        int side = Math.min(w, h);
        if (guest == null && shot == Shot.FREE) {
            // As the face zooms in, leave space for the label at the left of the banner.
            float center = wide ? w * (.705f + .07f * (zoom - 1f)) : w / 2f;
            int portraitWidth = wide ? (int) (w * .59f) : Math.min(w, (int) (side * 1.3f));
            int portraitHeight = (int) (side * (h > w ? 1.04f : .95f));
            canvas.save();
            canvas.scale(zoom, zoom, center, zoom < 1 ? h : h - portraitHeight * .83f);
            canvas.translate(center - portraitWidth / 2f, h - portraitHeight);
            subject.drawPortrait(canvas, portraitWidth, portraitHeight, false);
            canvas.restore();
        } else {
            drawShot(canvas);
        }
        if (layer != 0) canvas.restoreToCount(layer);
        if (name == null) return;

        if (landscape != null) {
            image.setShader(wide
                    ? new LinearGradient(0, 0, w * .7f, 0, 0xe509131a, 0, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, h, 0, h - side * .34f, 0xe509131a, 0, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, image);
            image.setShader(null);
        }
        text.setColor(Color.WHITE);
        text.setTextSize(wide ? 145 : 103);
        float room = w * (wide ? .37f : .76f);
        if (text.measureText(name) > room) text.setTextSize(text.getTextSize() * room / text.measureText(name));
        float label = text.measureText(name);
        float left = wide ? w * .064f : (w - label - 88) / 2f;
        float baseline = wide ? h * .54f : h - 78;
        float size = wide ? 108 : 74;
        float top = wide ? baseline - text.getTextSize() * .84f - size - 24 : baseline - 70;
        logo.setBounds((int) left, (int) top, (int) (left + size * .85f), (int) (top + size));
        logo.draw(canvas);
        text.setShadowLayer(7, 0, 4, 0x99000000);
        canvas.drawText(name, wide ? left : left + 88, baseline, text);
    }

    private void drawShot(Canvas canvas) {
        boolean selfie = shot == Shot.SELFIE;
        float elevation = selfie ? 17 : 9;
        float top = subject.project(elevation, RIGHT_ARM);
        if (guest != null) {
            // Coordinated poses keep both props in the outside hands.
            top = Math.max(top, guest.project(elevation, shot == Shot.FREE ? RIGHT_ARM : LEFT_ARM));
        }

        // A head is eight rig units wide. Zoom around the faces, not the feet.
        float gap = guest == null ? 0 : 10.6f + distance * .144f;
        float frame = guest == null ? 18f : Math.max(gap + 19f, (gap + 10f) * 1.4f);
        float unit = Math.min(widthPx / frame, heightPx / (top + 9.5f)) * zoom;
        unit = Math.min(unit, Math.min(widthPx / (gap + 10f), heightPx / (top + 1f)));
        float neck = Math.max(heightPx - 10.5f * unit, top * unit + heightPx * .045f);
        canvas.save();
        canvas.translate((widthPx - gap * unit) / 2, neck);
        canvas.scale(unit, unit);
        if (guest == null) {
            subject.drawParts(canvas, ALL);
        } else if (shot == Shot.BUDDIES || selfie) {
            // Both inside arms pass behind the torsos. Only the hand reaches over
            // the far shoulder, never across the other player's chest.
            drawGuest(canvas, gap, RIGHT_ARM);
            subject.drawParts(canvas, BODY | RIGHT_ARM);
            drawGuest(canvas, gap, LEFT_ARM);
            subject.drawParts(canvas, LEFT_ARM);
            drawGuest(canvas, gap, BODY);
            subject.drawParts(canvas, HEAD);
            drawGuest(canvas, gap, HEAD);
        } else {
            subject.drawParts(canvas, ALL & ~HEAD);
            drawGuest(canvas, gap, ALL & ~HEAD);
            subject.drawParts(canvas, HEAD);
            drawGuest(canvas, gap, HEAD);
        }
        canvas.restore();
    }

    private void drawGuest(Canvas canvas, float gap, int parts) {
        canvas.save();
        canvas.translate(gap, 0);
        guest.drawParts(canvas, parts);
        canvas.restore();
    }
}
