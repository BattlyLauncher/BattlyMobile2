package com.kdt.mcgui;

import static net.kdt.pojavlaunch.fragments.ProfileEditorFragment.DELETED_PROFILE;
import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.GridView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDialog;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.FragmentActivity;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.analytics.Telemetry;
import net.kdt.pojavlaunch.customcontrols.gamepad.GamepadMapStore;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.fragments.ProfileEditorFragment;
import net.kdt.pojavlaunch.fragments.ProfileTypeSelectFragment;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.profiles.ProfileAdapter;
import net.kdt.pojavlaunch.profiles.ProfileIconCache;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;

import fr.spse.extended_view.ExtendedTextView;

/** Home delegates instance selection and the long-press editor shortcut to this view. */
public class mcVersionSpinner extends ExtendedTextView {
    private final ProfileAdapter mProfileAdapter;
    private int mSelectedIndex;
    private Dialog mPicker;
    private Dialog mDeleteConfirmation;

    public mcVersionSpinner(@NonNull Context context) {
        this(context, null);
    }

    public mcVersionSpinner(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, android.R.attr.textViewStyle);
    }

    public mcVersionSpinner(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mProfileAdapter = new ProfileAdapter(v -> {
            FragmentActivity activity = hostActivity();
            dismissPicker();
            if (activity != null) openProfileEditor(activity);
        }, this::confirmDeleteProfile);

        String requested = (String) ExtraCore.consumeValue(ExtraConstants.REFRESH_VERSION_SPINNER);
        int index = DELETED_PROFILE.equals(requested) ? 0
                : mProfileAdapter.resolveProfileIndex(requested == null ? getSavedProfileKey() : requested);
        if (index >= 0) setProfileSelection(index);
        else setSelection(0);

        setOnClickListener(v -> showPicker());
    }

    public void setProfileSelection(int position) {
        String profileKey = mProfileAdapter.getItem(position);
        if (profileKey == null) return;
        setSelection(position);
        if (LauncherPreferences.DEFAULT_PREF != null) {
            LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, profileKey)
                    .apply();
        }
        Telemetry.logProfileSelected(profileKey);
        FragmentActivity activity = hostActivity();
        if (activity instanceof LauncherActivity) {
            ((LauncherActivity) activity).refreshHomeProfileUi();
        }
    }

    public void setSelection(int position) {
        String key = mProfileAdapter.getItem(position);
        if (key == null) return;
        mSelectedIndex = position;
        mProfileAdapter.setSelectedKey(key);
    }

    public void openProfileEditor(FragmentActivity activity) {
        if (mProfileAdapter.getCount() == 0) {
            createProfile(activity);
        } else {
            Tools.swapFragment(activity, ProfileEditorFragment.class, ProfileEditorFragment.TAG, null);
        }
    }

    private void createProfile(FragmentActivity activity) {
        Tools.swapFragment(activity, ProfileTypeSelectFragment.class, ProfileTypeSelectFragment.TAG, null);
    }

    public void reloadProfiles() {
        mProfileAdapter.reloadProfiles();
        setSelection(Math.max(0, mProfileAdapter.resolveProfileIndex(getSavedProfileKey())));
    }

    @Nullable
    private FragmentActivity hostActivity() {
        Context context = getContext();
        while (context instanceof ContextWrapper && !(context instanceof FragmentActivity)) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        return context instanceof FragmentActivity ? (FragmentActivity) context : null;
    }

    private void showPicker() {
        if (!isAttachedToWindow() || mPicker != null) return;
        FragmentActivity activity = hostActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        AppCompatDialog dialog = new AppCompatDialog(activity);
        dialog.supportRequestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(R.string.launcher_select_instance);
        dialog.setCanceledOnTouchOutside(true);
        View panel = inflate(dialog.getContext(), R.layout.spinner_mc_version, null);
        dialog.setContentView(panel);
        Window window = dialog.getWindow();
        window.setGravity(Gravity.CENTER);
        window.setDimAmount(0.58f);
        window.setBackgroundDrawable(LauncherUi.shape(activity, 0xff101a21, 0xff34434b, 8));

        GridView grid = panel.findViewById(R.id.profile_picker_grid);
        grid.setAdapter(mProfileAdapter);
        grid.setOnItemClickListener((parent, row, position, id) -> {
            dialog.dismiss();
            GamepadMapStore.invalidate();
            setProfileSelection(position);
        });
        panel.findViewById(R.id.profile_picker_close).setOnClickListener(v -> dialog.dismiss());
        panel.findViewById(R.id.profile_picker_create).setOnClickListener(v -> {
            dialog.dismiss();
            createProfile(activity);
        });

        // The spinner itself is an invisible 1dp view. Size against the host, including on resize.
        View host = getRootView();
        OnLayoutChangeListener resize = (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) {
                sizePicker(window, panel, grid, host);
            }
        };
        dialog.setOnDismissListener(d -> {
            host.removeOnLayoutChangeListener(resize);
            grid.setAdapter(null);
            if (mPicker == dialog) mPicker = null;
        });
        mPicker = dialog;
        host.addOnLayoutChangeListener(resize);
        sizePicker(window, panel, grid, host);
        dialog.show();
        OneShotPreDrawListener.add(grid, () -> {
            if (!dialog.isShowing() || grid.getChildCount() == 0) return;
            View active = grid.getChildAt(mSelectedIndex - grid.getFirstVisiblePosition());
            if (active == null || active.getBottom() > grid.getHeight() - grid.getPaddingBottom()) {
                int rowHeight = grid.getChildAt(0).getHeight();
                grid.smoothScrollToPositionFromTop(mSelectedIndex,
                        Math.max(0, (grid.getHeight() - rowHeight) / 2), 160);
            }
        });
    }

    private void sizePicker(Window window, View panel, GridView grid, View host) {
        Context context = getContext();
        int available = host.getWidth() - dp(context, 32);
        float fontScale = getResources().getConfiguration().fontScale;
        int width = Math.min(available, dp(context, 704));
        boolean wide = mProfileAdapter.getCount() > 1
                && width >= dp(context, 632) * Math.max(1f, fontScale);
        grid.setNumColumns(wide ? 2 : 1);
        if (!wide) width = Math.min(width, dp(context, 448));
        int maxHeight = Math.min(host.getHeight() - dp(context, 40), dp(context, 416));
        if (width <= 0 || maxHeight <= 0) return;
        panel.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        window.setLayout(width, panel.getMeasuredHeight());
    }

    private String getSavedProfileKey() {
        return LauncherPreferences.DEFAULT_PREF == null ? ""
                : LauncherPreferences.DEFAULT_PREF.getString(
                        LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
    }

    private void confirmDeleteProfile(String profileKey, CharSequence label) {
        if (mDeleteConfirmation != null && mDeleteConfirmation.isShowing()) return;
        mDeleteConfirmation = Tools.showStyledDialog(Tools.createStyledDialogBuilder(getContext())
                .setTitle(R.string.global_delete)
                .setMessage(getContext().getString(R.string.profile_delete_confirm) + "\n\n" + label)
                .setPositiveButton(R.string.global_yes, (dialog, which) -> {
                    if (LauncherProfiles.mainProfileJson.profiles.size() <= 1) return;
                    ProfileIconCache.dropIcon(profileKey);
                    LauncherProfiles.mainProfileJson.profiles.remove(profileKey);
                    LauncherProfiles.write();
                    // This picker refreshes immediately; a queued deletion would reset the next home visit.
                    if (profileKey.equals(getSavedProfileKey())) {
                        mProfileAdapter.reloadProfiles();
                        setProfileSelection(0);
                    } else {
                        reloadProfiles();
                    }
                    dismissPicker();
                })
                .setNegativeButton(R.string.global_no, null));
        mDeleteConfirmation.setOnDismissListener(d -> {
            if (mDeleteConfirmation == d) mDeleteConfirmation = null;
        });
    }

    private void dismissPicker() {
        if (mPicker != null) mPicker.dismiss();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mDeleteConfirmation != null) mDeleteConfirmation.dismiss();
        dismissPicker();
        super.onDetachedFromWindow();
    }

    public ProfileAdapter getProfileAdapter() {
        return mProfileAdapter;
    }
}
