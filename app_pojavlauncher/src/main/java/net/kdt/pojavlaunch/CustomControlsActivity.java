package net.kdt.pojavlaunch;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import androidx.core.view.GravityCompat;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.drawerlayout.widget.DrawerLayout;

import net.kdt.pojavlaunch.customcontrols.ControlData;
import net.kdt.pojavlaunch.customcontrols.ControlDeviceImageManager;
import net.kdt.pojavlaunch.customcontrols.ControlDrawerData;
import net.kdt.pojavlaunch.customcontrols.ControlJoystickData;
import net.kdt.pojavlaunch.customcontrols.ControlLayout;
import net.kdt.pojavlaunch.customcontrols.EditorExitable;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;

public class CustomControlsActivity extends BaseActivity implements EditorExitable {
    public static final String EXTRA_PROFILES = "openControlProfiles";
    public static final String EXTRA_PREVIEW_CONTROL_PATH = "previewControlPath";
    public static final String EXTRA_PREVIEW_CONTROL_NAME = "previewControlName";

    // Same order as menu_customcontrol_customactivity. Save lives in the fixed footer.
    private static final int ACTION_SAVE = 8;
    private static final int[] ACTION_ICONS = {
            R.drawable.ic_add, R.drawable.bui_layers, R.drawable.bui_gamepad_2,
            R.drawable.bui_cpu, R.drawable.ic_battly_mic, R.drawable.ic_battly_headphones,
            R.drawable.bui_monitor, R.drawable.bui_folder_open, R.drawable.bui_check,
            R.drawable.bui_sliders_horizontal, R.drawable.bui_share_2
    };

    private DrawerLayout mDrawerLayout;
    private View mDrawerPanel;
    private View mPullDrawerButton;
    private LinearLayout mInstalledControlsContainer;
    private LinearLayout mActionsContainer;
    private TextView mEmptyInstalledControls;
    private TextView mHintView;
    private TextView mPreviewBadge;
    private ControlLayout mControlLayout;
    private boolean mPreviewMode;
    private String mPreviewPath;
    private final ActivityResultLauncher<String[]> mControlImagePicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), this::onControlImagePicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_custom_controls);

        mControlLayout = findViewById(R.id.customctrl_controllayout);
        mDrawerLayout = findViewById(R.id.customctrl_drawerlayout);
        mDrawerPanel = findViewById(R.id.customctrl_drawer_panel);
        mPullDrawerButton = findViewById(R.id.drawer_button);
        mInstalledControlsContainer = findViewById(R.id.customctrl_installed_controls_container);
        mActionsContainer = findViewById(R.id.customctrl_actions_container);
        mEmptyInstalledControls = findViewById(R.id.customctrl_empty_installed);
        mHintView = findViewById(R.id.customctrl_hint);
        mPreviewBadge = findViewById(R.id.customctrl_preview_badge);

        mDrawerLayout.setDrawerTitle(GravityCompat.END, getString(R.string.customctrl_editor_title));
        androidx.appcompat.widget.TooltipCompat.setTooltipText(mPullDrawerButton, getString(R.string.customctrl_editor_title));
        mPullDrawerButton.setAlpha(1f);
        mPullDrawerButton.setBackground(LauncherUi.shape(this, 0xff10191f, LauncherUi.MINT, 8));
        LauncherMotion.press(mPullDrawerButton);
        mPullDrawerButton.setOnClickListener(v -> mDrawerLayout.openDrawer(mDrawerPanel));
        View close = findViewById(R.id.customctrl_close_panel);
        LauncherMotion.press(close);
        close.setOnClickListener(v -> mDrawerLayout.closeDrawers());
        mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);

        mPreviewPath = getIntent().getStringExtra(EXTRA_PREVIEW_CONTROL_PATH);
        mPreviewMode = mPreviewPath != null && !mPreviewPath.isEmpty();
        if (mPreviewMode) {
            configurePreviewMode();
        } else {
            populateActionItems();
            refreshInstalledControls();
        }

        mControlLayout.setModifiable(true);
        try {
            mControlLayout.loadLayout(mPreviewMode ? mPreviewPath : LauncherPreferences.PREF_DEFAULTCTRL_PATH);
            if (!mPreviewMode && savedInstanceState == null && getIntent().getBooleanExtra(EXTRA_PROFILES, false)) {
                mControlLayout.openProfiles(this::activateProfile);
            }
        } catch (IOException e) {
            Tools.showError(this, e);
        }
    }

    private void configurePreviewMode() {
        String previewName = getIntent().getStringExtra(EXTRA_PREVIEW_CONTROL_NAME);
        mPullDrawerButton.setVisibility(View.GONE);
        mDrawerPanel.setVisibility(View.GONE);
        mHintView.setText(R.string.customctrl_preview_hint);
        mHintView.setVisibility(View.VISIBLE);
        mPreviewBadge.setText(getString(
                R.string.customctrl_preview_badge,
                previewName == null || previewName.isEmpty()
                        ? getString(R.string.customctrl_preview_fallback_name)
                        : previewName));
        mPreviewBadge.setVisibility(View.VISIBLE);
    }

    private void populateActionItems() {
        String[] labels = getResources().getStringArray(R.array.menu_customcontrol_customactivity);
        mActionsContainer.removeAllViews();
        View profiles = findViewById(R.id.customctrl_profiles);
        profiles.setBackground(LauncherUi.shape(this, 0xff19252c, 0x29ffffff, 8));
        profiles.setOnClickListener(v -> {
            mDrawerLayout.closeDrawers();
            mControlLayout.openProfiles(this::activateProfile);
        });
        for (int position = 0; position < labels.length; position++) {
            final int action = position;
            TextView item;
            if (action == ACTION_SAVE) {
                item = findViewById(R.id.customctrl_save);
            } else {
                int icon = action < ACTION_ICONS.length ? ACTION_ICONS[action] : R.drawable.bui_settings;
                item = createDrawerItem(labels[position], icon, false);
                mActionsContainer.addView(item);
            }
            item.setOnClickListener(v -> {
                handleAction(action);
                mDrawerLayout.closeDrawers();
            });
        }
    }

    private void handleAction(int position) {
        switch (position) {
            case 0:
                mControlLayout.addControlButton(new ControlData("New"));
                break;
            case 1:
                mControlLayout.addDrawer(new ControlDrawerData());
                break;
            case 2:
                mControlLayout.addJoystickButton(new ControlJoystickData());
                break;
            case 3:
                mControlLayout.addControlButton(ControlData.createPerformanceWidget());
                break;
            case 4:
                mControlLayout.addControlButton(ControlData.createVoiceMicrophoneWidget());
                break;
            case 5:
                mControlLayout.addControlButton(ControlData.createVoiceAudioWidget());
                break;
            case 6:
                addDeviceImage();
                break;
            case 7:
                mControlLayout.openLoadDialog();
                break;
            case ACTION_SAVE:
                mControlLayout.openSaveDialog(this);
                break;
            case 9:
                mControlLayout.openSetDefaultDialog();
                break;
            case 10:
                exportCurrentControl();
                break;
            default:
                break;
        }
    }

    private void addDeviceImage() {
        ControlDeviceImageManager.showSourcePicker(this, source -> {
            if (ControlDeviceImageManager.SOURCE_CUSTOM.equals(source)) {
                mControlImagePicker.launch(new String[]{"image/*"});
                return;
            }
            mControlLayout.addControlButton(ControlData.createDeviceImageWidget(source, ""));
        });
    }

    private void onControlImagePicked(Uri uri) {
        if (uri == null) return;
        try {
            String imagePath = ControlDeviceImageManager.importCustomImage(this, uri);
            mControlLayout.addControlButton(ControlData.createDeviceImageWidget(
                    ControlDeviceImageManager.SOURCE_CUSTOM, imagePath));
        } catch (IOException error) {
            Tools.showError(this, error);
        }
    }

    private void exportCurrentControl() {
        try {
            Uri contentUri = DocumentsContract.buildDocumentUri(
                    getString(R.string.storageProviderAuthorities),
                    mControlLayout.saveToDirectory(mControlLayout.mLayoutFileName));

            Intent shareIntent = new Intent();
            shareIntent.setAction(Intent.ACTION_SEND);
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            shareIntent.setType("application/json");

            Intent sendIntent = Intent.createChooser(shareIntent, mControlLayout.mLayoutFileName);
            startActivity(sendIntent);
        } catch (Exception e) {
            Tools.showError(this, e);
        }
    }

    private void activateProfile(String path) {
        LauncherPreferences.PREF_DEFAULTCTRL_PATH = path;
        LauncherPreferences.DEFAULT_PREF.edit().putString("defaultCtrl", path).apply();
        refreshInstalledControls();
    }

    private void refreshInstalledControls() {
        mInstalledControlsContainer.removeAllViews();
        File controlsDir = new File(Tools.CTRLMAP_PATH);
        File[] files = controlsDir.exists()
                ? controlsDir.listFiles(file -> file.isFile() && file.getName().endsWith(".json"))
                : null;
        if (files == null || files.length == 0) {
            mEmptyInstalledControls.setVisibility(View.VISIBLE);
            return;
        }

        Arrays.sort(files, Comparator.comparing(file -> file.getName().toLowerCase()));
        mEmptyInstalledControls.setVisibility(View.GONE);
        for (File file : files) {
            boolean isSelected = file.getAbsolutePath().equals(LauncherPreferences.PREF_DEFAULTCTRL_PATH);
            TextView item = createDrawerItem(stripJsonExtension(file.getName()), R.drawable.bui_gamepad_2, isSelected);
            item.setOnClickListener(v -> {
                mControlLayout.selectProfile(file, this::activateProfile);
                mDrawerLayout.closeDrawers();
            });
            mInstalledControlsContainer.addView(item);
        }
    }

    private TextView createDrawerItem(String label, int icon, boolean selected) {
        int tint = selected ? LauncherUi.MINT : LauncherUi.MUTED;
        TextView item = LauncherUi.label(this, label, 13, selected ? LauncherUi.MINT : 0xffffffff);
        item.setSelected(selected);
        item.setFocusable(true);
        item.setMaxLines(2);
        item.setMinHeight(dp(40));
        item.setPaddingRelative(dp(10), dp(6), dp(10), dp(6));
        item.setCompoundDrawablePadding(dp(9));
        item.setCompoundDrawablesRelative(LauncherUi.icon(this, icon, 18, tint), null,
                selected ? LauncherUi.icon(this, R.drawable.bui_check, 17, tint) : null, null);
        item.setBackground(LauncherUi.shape(this, selected ? 0xff203d3a : 0xff19252c,
                selected ? 0x9092efd2 : 0x29ffffff, 6));
        LauncherMotion.press(item);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(5);
        item.setLayoutParams(params);
        return item;
    }

    private static String stripJsonExtension(String fileName) {
        return fileName.endsWith(".json")
                ? fileName.substring(0, fileName.length() - 5)
                : fileName;
    }

    private int dp(int value) {
        return LauncherUi.dp(this, value);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!mPreviewMode && mInstalledControlsContainer != null) {
            refreshInstalledControls();
        }
    }

    @Override
    public void onBackPressed() {
        if (mDrawerLayout.isDrawerOpen(mDrawerPanel)) {
            mDrawerLayout.closeDrawers();
        } else if (mPreviewMode) {
            super.onBackPressed();
        } else {
            mControlLayout.askToExit(this);
        }
    }

    @Override
    public void exitEditor() {
        super.onBackPressed();
    }
}
