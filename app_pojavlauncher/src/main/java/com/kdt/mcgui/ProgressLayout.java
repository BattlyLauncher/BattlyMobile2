package com.kdt.mcgui;


import android.content.Context;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.progresskeeper.ProgressListener;
import net.kdt.pojavlaunch.progresskeeper.ProgressState;
import net.kdt.pojavlaunch.progresskeeper.TaskCountListener;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftLauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.IOException;
import java.util.ConcurrentModificationException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;


/** The queue is a projection of active work, not another task in the launch gate. */
public class ProgressLayout extends ConstraintLayout implements View.OnClickListener, TaskCountListener, ProgressListener {
    public static final String UNPACK_RUNTIME = "unpack_runtime";
    public static final String DOWNLOAD_MINECRAFT = "download_minecraft";
    public static final String DOWNLOAD_VERSION_LIST = "download_verlist";
    public static final String AUTHENTICATE_MICROSOFT = "authenticate_microsoft";
    public static final String INSTALL_MODPACK = "install_modpack";
    public static final String EXTRACT_COMPONENTS = "extract_components";
    public static final String EXTRACT_SINGLE_FILES = "extract_single_files";
    private static final Set<String> sMutedProgressKeys = new HashSet<>();

    public ProgressLayout(@NonNull Context context) {
        super(context);
        init();
    }
    public ProgressLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }
    public ProgressLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }
    public ProgressLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        init();
    }

    private final Set<String> mObserved = new HashSet<>();
    private final AtomicBoolean mPosted = new AtomicBoolean();
    private final Runnable mRefresh = this::refresh;
    private BattlyProgressTaskView.Display mSummary;
    private int mDisplayedCount;
    private Insets mInsets = Insets.NONE;
    private final int[] mPosition = new int[2];
    private boolean mExpanded;
    private LinearLayout mLinearLayout;
    private View mTaskScroll;

    public static final class Tasks extends android.widget.ScrollView {
        public Tasks(Context context, AttributeSet attrs) {
            super(context, attrs);
        }

        @Override protected void onMeasure(int width, int height) {
            int limit = LauncherUi.dp(getContext(), 240);
            if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED) {
                // LinearLayout has already subtracted the strip. Leave room for the launcher above it.
                int available = MeasureSpec.getSize(height);
                int room = Math.max(LauncherUi.dp(getContext(), 48), available - LauncherUi.dp(getContext(), 100));
                limit = Math.min(limit, Math.min(available * 3 / 5, room));
                limit = Math.min(limit, Math.max(0, available - LauncherUi.dp(getContext(), 52)));
            }
            super.onMeasure(width, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
        }
    }

    private TextView mTaskBadge;
    private ImageView mFlipArrow;



    public void observe(String progressKey){
        if (mObserved.add(progressKey)) ProgressKeeper.addListener(progressKey, this);
    }

    public static void setProgressMuted(String progressKey, boolean muted) {
        synchronized (ProgressLayout.class) {
            if (muted) sMutedProgressKeys.add(progressKey);
            else sMutedProgressKeys.remove(progressKey);
        }
        ProgressKeeper.refreshVisibility(progressKey);
    }

    private static synchronized boolean isProgressMuted(String progressKey) {
        return sMutedProgressKeys.contains(progressKey);
    }

    public void cleanUpObservers() {
        for (String key : mObserved) ProgressKeeper.removeListener(key, this);
        mObserved.clear();
        removeCallbacks(mRefresh);
        mSummary.stop();
        mPosted.set(false);
    }

    public boolean hasProcesses() {
        for (ProgressState task : ProgressKeeper.snapshot()) {
            if (DOWNLOAD_VERSION_LIST.equals(task.key)) continue;
            if (INSTALL_MODPACK.equals(task.key) && !isProgressMuted(task.key)
                    && isOtherInstance(task.destination)) continue;
            return true;
        }
        return false;
    }

    // A background transfer to a separate instance cannot overwrite the files we are about to launch.
    private static boolean isOtherInstance(File destination) {
        MinecraftLauncherProfiles profiles = LauncherProfiles.mainProfileJson;
        if (destination == null || profiles == null || profiles.profiles == null
                || LauncherPreferences.DEFAULT_PREF == null) return false;
        String key = LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, "");
        MinecraftProfile current = profiles.profiles.get(key);
        if (current == null) return false;
        try {
            String active = Tools.getGameDirPath(current).getCanonicalPath() + File.separator;
            String target = destination.getCanonicalPath() + File.separator;
            if (target.startsWith(active) || active.startsWith(target)) return false;
            // Staging folders, e.g. a world archive in cache, don't identify the final instance.
            for (MinecraftProfile profile : profiles.profiles.values()) {
                if (profile == null || profile == current) continue;
                File root = Tools.getGameDirPath(profile);
                if ((destination.equals(root) || root.equals(destination.getParentFile()))
                        && target.startsWith(root.getCanonicalPath() + File.separator)) return true;
            }
            return false;
        } catch (IOException | ConcurrentModificationException ignored) {
            // The profile list can change during an install. Keep the existing launch guard.
            return false;
        }
    }


    private void init(){
        inflate(getContext(), R.layout.view_progress, this);
        mLinearLayout = findViewById(R.id.progress_linear_layout);
        mTaskScroll = findViewById(R.id.progress_task_scroll);
        mTaskBadge = findViewById(R.id.progress_task_badge);
        TextView metrics = findViewById(R.id.progress_rate);
        mSummary = new BattlyProgressTaskView.Display(findViewById(R.id.progress_summary_icon),
                findViewById(R.id.progress_title), findViewById(R.id.progress_generic_progressbar),
                findViewById(R.id.progress_summary_percent), metrics);
        metrics.setMaxWidth(getResources().getDisplayMetrics().widthPixels * 2 / 5);
        mFlipArrow = findViewById(R.id.progress_flip_arrow);
        mFlipArrow.setRotation(180f);
        View summary = findViewById(R.id.progress_summary);
        summary.setOnClickListener(this);
        summary.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(mExpanded ? AccessibilityNodeInfo.ACTION_COLLAPSE : AccessibilityNodeInfo.ACTION_EXPAND);
            }

            @Override public boolean performAccessibilityAction(View host, int action, Bundle args) {
                if (action == (mExpanded ? AccessibilityNodeInfo.ACTION_COLLAPSE : AccessibilityNodeInfo.ACTION_EXPAND))
                    return host.performClick();
                return super.performAccessibilityAction(host, action, args);
            }
        });
        ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
            mInsets = insets.getInsets(WindowInsetsCompat.Type.ime() | WindowInsetsCompat.Type.navigationBars());
            applyOverlap();
            return insets;
        });
        addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            applyOverlap();
            int width = (right - left - getPaddingLeft() - getPaddingRight()) * 2 / 5;
            if (width > 0 && metrics.getMaxWidth() != width) {
                metrics.setMaxWidth(width);
                mSummary.showMetrics();
            }
        });
        setVisibility(GONE);
    }

    private void applyOverlap() {
        if (!isLaidOut() || getVisibility() != VISIBLE) return;
        // Fullscreen can draw under the IME; adjustResize may already have removed part or all of it.
        View root = getRootView();
        getLocationInWindow(mPosition);
        int left = Math.max(0, mInsets.left - Math.max(0, mPosition[0]));
        int right = Math.max(0, mInsets.right - Math.max(0, root.getWidth() - mPosition[0] - getWidth()));
        int bottom = Math.max(0, mInsets.bottom - Math.max(0, root.getHeight() - mPosition[1] - getHeight()));
        if (getPaddingLeft() != left || getPaddingRight() != right || getPaddingBottom() != bottom)
            setPadding(left, 0, right, bottom);
    }


    /** Update the progress bar content */
    public static void setProgress(String progressKey, int progress){
        ProgressKeeper.submitProgress(progressKey, progress, -1, (Object)null);
    }

    /** Update the text and progress content */
    public static void setProgress(String progressKey, int progress, @StringRes int resource, Object... message){
        ProgressKeeper.submitProgress(progressKey, progress, resource, message);
    }

    /** Update the text and progress content */
    public static void setProgress(String progressKey, int progress, String message){
        setProgress(progressKey,progress, -1, message);
    }

    /** Update the text and progress content */
    public static void clearProgress(String progressKey){
        setProgress(progressKey, -1, -1);
    }

    @Override
    public void onClick(View v) {
        setExpanded(mTaskScroll.getVisibility() == GONE);
    }

    public void setExpanded(boolean expand) {
        mExpanded = expand;
        mTaskScroll.setVisibility(expand ? VISIBLE : GONE);
        mFlipArrow.animate().rotation(expand ? 0f : 180f).setDuration(160).start();
        scheduleRefresh();
    }

    @Override public void onUpdateTaskCount(int count) { scheduleRefresh(); }
    @Override public void onProgressStarted() { scheduleRefresh(); }
    @Override public void onProgressUpdated(int progress, int resid, Object... args) { scheduleRefresh(); }
    @Override public void onProgressEnded() { scheduleRefresh(); }
    @Override public void onVisibilityChanged() { scheduleRefresh(); }

    private void scheduleRefresh() {
        if (mPosted.compareAndSet(false, true)) post(mRefresh);
    }

    private void refresh() {
        mPosted.set(false);
        List<ProgressState> tasks = ProgressKeeper.snapshot();
        int count = 0;
        ProgressState first = null;
        for (ProgressState task : tasks) {
            if (!mObserved.contains(task.key) || isProgressMuted(task.key)) continue;
            if (first == null || (first.transfer == null && task.transfer != null)) first = task;
            if (mExpanded) {
                BattlyProgressTaskView row = (BattlyProgressTaskView) mLinearLayout.getChildAt(count);
                if (row == null) {
                    row = new BattlyProgressTaskView(getContext());
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
                    params.bottomMargin = LauncherUi.dp(getContext(), 8);
                    mLinearLayout.addView(row, params);
                }
                row.bind(task);
            }
            count++;
        }
        int keep = mExpanded ? count : 0;
        while (mLinearLayout.getChildCount() > keep) mLinearLayout.removeViewAt(keep);
        if (first == null) {
            // showMainMenuProgress can arrive before the first worker publishes its state.
            if (getVisibility() == GONE) return;
            mSummary.stop();
            mExpanded = false;
            mTaskScroll.setVisibility(GONE);
            mFlipArrow.animate().cancel();
            mFlipArrow.setRotation(180f);
            setVisibility(GONE);
            return;
        }
        if (mDisplayedCount != count) {
            mDisplayedCount = count;
            mTaskBadge.setText(java.text.NumberFormat.getIntegerInstance().format(count));
            mTaskBadge.setContentDescription(getContext().getString(R.string.progresslayout_tasks_in_progress, count));
        }
        if (mExpanded) mSummary.showQueueTitle();
        else mSummary.bind(first);
        if (getVisibility() != VISIBLE) {
            setVisibility(VISIBLE);
            ViewCompat.requestApplyInsets(this);
        }
    }
}
