package net.kdt.pojavlaunch.customcontrols.buttons;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import net.kdt.pojavlaunch.customcontrols.ControlData;

/** Shared by the editor swatches and the controls. Geometry is built only on resize. */
public final class ControlSkin extends Drawable {
    public enum Style {
        CLASSIC(null, Color.WHITE),
        PIXEL("pixel", 0xfff6edd6),
        PULSE("pulse", 0xff85f6cf),
        ORBIT("orbit", 0xff93d5ff);

        public final String id;
        public final int accent;

        Style(String id, int accent) {
            this.id = id;
            this.accent = accent;
        }

        public static Style of(ControlData data) {
            if (data.controlStyle == null) return CLASSIC;
            switch (data.controlStyle) {
                case "pixel": return PIXEL;
                case "pulse": return PULSE;
                case "orbit": return ORBIT;
                default: return CLASSIC;
            }
        }
    }

    public static boolean supports(ControlData data) {
        return !data.isPerformanceWidget() && !data.isVoiceWidget() && !data.isDeviceImageWidget();
    }

    public static int accent(ControlData data) {
        return data.styleAccent == null ? Style.of(data).accent : data.styleAccent | 0xff000000;
    }

    static boolean install(ControlInterface control, boolean joystick) {
        ControlData data = control.getProperties();
        Style style = Style.of(data);
        if (style == Style.CLASSIC || !supports(data)) return false;
        control.getControlView().setBackground(new ControlSkin(style, joystick, false,
                accent(data), data.bgColor, data.strokeColor, control.strokePixels()));
        return true;
    }

    public static ControlSkin preview(Style style, boolean joystick, int size, int accent) {
        ControlSkin skin = new ControlSkin(style, joystick, true, accent, 0x99061118, 0, 0);
        skin.setBounds(0, 0, size, size);
        return skin;
    }

    private final Style style;
    private final boolean joystick, preview;
    private final int highlight, background, border;
    private final float borderWidth;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path();
    private final Path details = new Path();
    private final RectF box = new RectF();
    private float unit;
    private int alpha = 255;

    private ControlSkin(Style style, boolean joystick, boolean preview, int highlight,
                        int background, int border, float borderWidth) {
        this.style = style;
        this.joystick = joystick;
        this.preview = preview;
        this.highlight = highlight;
        this.background = background;
        this.border = border;
        this.borderWidth = borderWidth;
    }

    @Override protected void onBoundsChange(Rect bounds) {
        outline.rewind();
        details.rewind();
        box.set(bounds);
        float size = Math.min(box.width(), box.height());
        unit = size / 32f;
        float padding = Math.min(size / 5f, Math.max(unit, borderWidth / 2f));
        box.inset(padding, padding);
        float left = box.left, right = box.right, top = box.top, bottom = box.bottom;
        float x = box.centerX(), y = box.centerY();
        switch (style) {
            case PIXEL:
                outline.addRect(box, Path.Direction.CW);
                details.moveTo(left + unit, bottom - unit);
                details.lineTo(left + unit, top + unit);
                details.lineTo(right - unit, top + unit);
                break;
            case PULSE:
                float cut = unit * 6;
                outline.moveTo(left + cut, top);
                outline.lineTo(right - cut, top);
                outline.lineTo(right, top + cut);
                outline.lineTo(right, bottom - cut);
                outline.lineTo(right - cut, bottom);
                outline.lineTo(left + cut, bottom);
                outline.lineTo(left, bottom - cut);
                outline.lineTo(left, top + cut);
                outline.close();
                details.moveTo(left + cut, top);
                details.lineTo(left, top + cut);
                details.moveTo(right - cut, bottom);
                details.lineTo(right, bottom - cut);
                break;
            default:
                float radius = style == Style.CLASSIC && !joystick ? unit * 4 : size / 2f;
                outline.addRoundRect(box, radius, radius, Path.Direction.CW);
                if (style == Style.ORBIT) {
                    details.addArc(box, 124, 112);
                    details.addArc(box, -56, 112);
                }
        }
        if (joystick && style != Style.CLASSIC) {
            float dy = top + unit * 4, dx = left + unit * 4;
            chevron(x, dy, 0, unit);
            chevron(x, bottom - unit * 4, 0, -unit);
            chevron(dx, y, unit, 0);
            chevron(right - unit * 4, y, -unit, 0);
        }
    }

    private void chevron(float x, float y, float dx, float dy) {
        details.moveTo(x + 2 * (dx - dy), y + 2 * (dy - dx));
        details.lineTo(x, y);
        details.lineTo(x + 2 * (dx + dy), y + 2 * (dy + dx));
    }

    private void ink(int color, int opacity, float width) {
        paint.setColor(color);
        paint.setAlpha(Color.alpha(color) * opacity * alpha / 65025);
        paint.setStyle(width == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeWidth(width);
    }

    @Override public void draw(Canvas canvas) {
        if (unit <= 0) return;
        ink(background, 255, 0);
        canvas.drawPath(outline, paint);
        if (style == Style.PIXEL) {
            ink(Color.BLACK, 145, unit * 2);
            canvas.drawPath(outline, paint);
            ink(highlight, 46, 0);
            canvas.drawPath(outline, paint);
        }
        ink(highlight, style == Style.CLASSIC ? 165 : 115, unit * 0.8f);
        canvas.drawPath(outline, paint);
        ink(highlight, 208, unit * (style == Style.PIXEL ? 1.65f : 1.3f));
        canvas.drawPath(details, paint);
        if (borderWidth > 0) {
            ink(border, 255, borderWidth);
            canvas.drawPath(outline, paint);
        }
        if (!preview) return;
        float x = box.centerX(), y = box.centerY();
        if (joystick) {
            ink(style == Style.CLASSIC ? Color.DKGRAY : highlight, 255, 0);
            canvas.drawCircle(x, y, unit * 6, paint);
        } else {
            ink(Color.WHITE, 255, unit * 2);
            canvas.drawLine(x - 5 * unit, y, x + 5 * unit, y, paint);
            canvas.drawLine(x, y - 5 * unit, x, y + 5 * unit, paint);
        }
    }

    void drawPress(Canvas canvas, Paint overlay) {
        canvas.drawPath(outline, overlay);
    }

    @Override public void setAlpha(int value) {
        alpha = value;
        invalidateSelf();
    }

    @Override public int getAlpha() { return alpha; }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

    @Override public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }
}
