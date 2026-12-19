package net.kdt.pojavlaunch.utils;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class PerformanceCenterGraph extends View {
    private final PerformanceCenterStats stats;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit;

    PerformanceCenterGraph(Context context, PerformanceCenterStats stats) {
        super(context);
        this.stats = stats;
        unit = getResources().getDisplayMetrics().density;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10,
                getResources().getDisplayMetrics()));
        setBackground(LauncherUi.shape(context, 0xff0a1319, 0, 6));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float top = Math.max(dp(getContext(), 7), paint.getTextSize() * 0.6f);
        float bottom = getHeight() - top;
        float right = getWidth() - 8 * unit;
        int ceiling = Math.max(60, (int) (Math.ceil(stats.maximum() / 30.0) * 30));
        String high = Integer.toString(ceiling);
        float left = 14 * unit + paint.measureText(high);
        if (right <= left || bottom <= top) return;

        paint.setColor(LauncherUi.MUTED);
        float offset = -(paint.ascent() + paint.descent()) / 2;
        canvas.drawText(high, 6 * unit, top + offset, paint);
        canvas.drawText("0", 6 * unit, bottom + offset, paint);
        paint.setColor(0x33ffffff);
        paint.setStrokeWidth(unit);
        for (int i = 0; i <= 2; i++) {
            float y = top + (bottom - top) * i / 2;
            canvas.drawLine(left, y, right, y, paint);
        }

        paint.setColor(LauncherUi.MINT);
        paint.setStrokeWidth(2 * unit);
        float step = (right - left) / (PerformanceCenterStats.CAPACITY - 1);
        float lastY = 0;
        for (int i = 0; i < PerformanceCenterStats.CAPACITY; i++) {
            int value = stats.sample(i);
            if (value <= 0) continue;
            float x = left + step * i;
            float y = bottom - (bottom - top) * value / ceiling;
            if (i > 0 && stats.sample(i - 1) > 0) canvas.drawLine(x - step, lastY, x, y, paint);
            canvas.drawCircle(x, y, i == PerformanceCenterStats.CAPACITY - 1 ? 3 * unit : unit, paint);
            lastY = y;
        }
    }
}
