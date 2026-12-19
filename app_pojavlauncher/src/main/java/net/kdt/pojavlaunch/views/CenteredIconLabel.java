package net.kdt.pojavlaunch.views;

import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import android.view.Gravity;

import androidx.appcompat.widget.AppCompatTextView;

/** Centers a single start drawable and its text together within equal-width choices. */
public final class CenteredIconLabel extends AppCompatTextView {
    public CenteredIconLabel(Context context, AttributeSet attrs) {
        super(context, attrs);
        setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        setMaxLines(1);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (getLayout() == null || getLayout().getLineCount() == 0) {
            super.onDraw(canvas);
            return;
        }
        int width = getWidth() - getCompoundPaddingLeft() - getCompoundPaddingRight();
        float offset = Math.max(0, width - getLayout().getLineWidth(0)) / 2f;
        int save = canvas.save();
        canvas.translate(getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -offset : offset, 0);
        super.onDraw(canvas);
        canvas.restoreToCount(save);
    }
}
