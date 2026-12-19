package net.kdt.pojavlaunch.customcontrols.handleview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import androidx.annotation.Nullable;
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat;

import net.kdt.pojavlaunch.R;

public class DrawerPullButton extends View {
    public DrawerPullButton(Context context) {super(context); init();}
    public DrawerPullButton(Context context, @Nullable AttributeSet attrs) {super(context, attrs); init();}

    private final Paint mBackgroundPaint = new Paint();
    private VectorDrawableCompat mDrawable;
    private float downX, downY, startX, startY;
    private boolean dragging;
    private Runnable onMoveFinished;

    public void setOnMoveFinished(Runnable listener) {
        onMoveFinished = listener;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!(getParent() instanceof View)) return super.onTouchEvent(event);
        View parent = (View) getParent();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                downX = event.getRawX();
                downY = event.getRawY();
                startX = getX();
                startY = getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downX;
                float dy = event.getRawY() - downY;
                if (!dragging && Math.hypot(dx, dy) < ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    return true;
                }
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                setX(Math.max(0, Math.min(parent.getWidth() - getWidth(), startX + dx)));
                setY(Math.max(0, Math.min(parent.getHeight() - getHeight(), startY + dy)));
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) performClick();
                else if (onMoveFinished != null) onMoveFinished.run();
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    setX(startX);
                    setY(startY);
                }
                dragging = false;
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void init(){
        mDrawable = VectorDrawableCompat.create(getContext().getResources(), R.drawable.ic_sharp_settings_24, null);
        setAlpha(0.33f);
        mBackgroundPaint.setColor(Color.BLACK);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (getBackground() != null) {
            // The standalone editor supplies its own button surface.
            mDrawable.setBounds(getPaddingLeft(), getPaddingTop(),
                    getWidth() - getPaddingRight(), getHeight() - getPaddingBottom());
            mDrawable.draw(canvas);
            return;
        }
        canvas.drawArc(getPaddingLeft(),-getHeight() + getPaddingBottom(),getWidth() - getPaddingRight(), getHeight() - getPaddingBottom(), 0, 180, true, mBackgroundPaint);

        mDrawable.setBounds(getPaddingLeft()/2, getPaddingTop()/2, getHeight() - getPaddingRight()/2, getHeight() - getPaddingBottom()/2);
        canvas.save();
        canvas.translate((getWidth()-getHeight())/2f, -getPaddingBottom()/2f);
        mDrawable.draw(canvas);
        canvas.restore();
    }
}
