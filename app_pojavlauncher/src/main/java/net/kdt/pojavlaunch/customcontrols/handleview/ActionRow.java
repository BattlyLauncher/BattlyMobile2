package net.kdt.pojavlaunch.customcontrols.handleview;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.LinearLayout;

import androidx.appcompat.widget.TooltipCompat;

import androidx.annotation.Nullable;
import androidx.core.math.MathUtils;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.utils.LauncherUi;

/**
 * Layout floating around a Control Button, displaying contextual actions
 */
public class ActionRow extends LinearLayout {

    public ActionRow(Context context) {
        super(context); init();
    }
    public ActionRow(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs); init();
    }

    public final ViewTreeObserver.OnPreDrawListener mFollowedViewListener = new ViewTreeObserver.OnPreDrawListener() {
        @Override
        public boolean onPreDraw() {
            if(mFollowedView == null || !mFollowedView.isShown()){
                hide();
                return true;
            }

            setNewPosition();
            return true;
        }
    };
    private final ActionButtonInterface[] actionButtons = new ActionButtonInterface[3];
    private View mFollowedView = null;
    private View hiddenDrawerButton;

    /** Add action buttons and configure them */
    private void init(){
        setTranslationZ(11);
        setVisibility(GONE);
        setOrientation(HORIZONTAL);
        setLayoutParams(new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        setBackgroundResource(R.drawable.bg_battly_popup);
        int inset = dp(getContext(), 3);
        setPadding(inset, inset, inset, inset);

        actionButtons[0] = new DeleteButton(getContext());
        actionButtons[1] = new CloneButton(getContext());
        actionButtons[2] = new AddSubButton(getContext());

        int[] icons = {R.drawable.ic_delete_compact, R.drawable.ic_battly_copy_line, R.drawable.bui_plus_line};
        for (int i = 0; i < actionButtons.length; i++) {
            Button button = (Button) actionButtons[i];
            button.setContentDescription(button.getText());
            TooltipCompat.setTooltipText(button, button.getText());
            button.setText(null);
            button.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33ffffff), null,
                    LauncherUi.shape(getContext(), 0xffffffff, 0, 6)));
            button.setBackgroundTintList(null);
            button.setCompoundDrawablePadding(0);
            button.setPadding(dp(getContext(), 11), 0, dp(getContext(), 11), 0);
            button.setCompoundDrawablesRelative(LauncherUi.icon(getContext(), icons[i], 20,
                    i == 0 ? 0xffff8c95 : LauncherUi.MINT), null, null, null);
            int size = dp(getContext(), 42);
            addView(button, new LayoutParams(size, size));
        }
        setElevation(dp(getContext(), 4));
    }

    public void setFollowedButton(ControlInterface controlInterface){
        if(mFollowedView != null)
            mFollowedView.getViewTreeObserver().removeOnPreDrawListener(mFollowedViewListener);

        for(ActionButtonInterface buttonInterface: actionButtons){
            buttonInterface.setFollowedView(controlInterface);
            ((View)(buttonInterface)).setVisibility(buttonInterface.shouldBeVisible() ? VISIBLE : GONE);
        }

        if (controlInterface == null) {
            hide();
            return;
        }
        // The drawer handle is a sibling above the editor, including its color picker.
        View drawer = getRootView().findViewById(R.id.drawer_button);
        if (drawer != null && drawer.getVisibility() == VISIBLE) {
            hiddenDrawerButton = drawer;
            drawer.setVisibility(INVISIBLE);
        }
        setVisibility(VISIBLE);
        mFollowedView = (View) controlInterface;
        mFollowedView.getViewTreeObserver().addOnPreDrawListener(mFollowedViewListener);
    }

    private void setNewPosition(){
        if(mFollowedView == null) return;
        ViewGroup parent = (ViewGroup) getParent();
        if (parent == null) return;
        int inset = dp(getContext(), 5);
        float x = mFollowedView.getX() + (mFollowedView.getWidth() - getWidth()) / 2f;
        float top = mFollowedView.getY() - getHeight() - inset;
        float y = top < inset ? mFollowedView.getY() + mFollowedView.getHeight() + inset : top;
        setX(MathUtils.clamp(x, inset, Math.max(inset, parent.getWidth() - getWidth() - inset)));
        setY(MathUtils.clamp(y, inset, Math.max(inset, parent.getHeight() - getHeight() - inset)));
    }

    @Override protected void onDetachedFromWindow() {
        hide();
        super.onDetachedFromWindow();
    }

    public void hide(){
        if(mFollowedView != null)
            mFollowedView.getViewTreeObserver().removeOnPreDrawListener(mFollowedViewListener);
        mFollowedView = null;
        if (hiddenDrawerButton != null) {
            if (hiddenDrawerButton.getVisibility() == INVISIBLE) hiddenDrawerButton.setVisibility(VISIBLE);
            hiddenDrawerButton = null;
        }
        setVisibility(GONE);
    }
}
