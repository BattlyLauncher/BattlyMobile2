package net.kdt.pojavlaunch.customcontrols;

import static android.content.Context.INPUT_METHOD_SERVICE;
import static net.kdt.pojavlaunch.Tools.currentDisplayMetrics;

import static org.lwjgl.glfw.CallbackBridge.isGrabbing;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.gson.JsonSyntaxException;
import com.kdt.pickafile.FileListView;
import com.kdt.pickafile.FileSelectedListener;

import net.kdt.pojavlaunch.MinecraftGLSurface;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlButton;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlDrawer;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlDeviceImage;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlInterface;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlJoystick;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlPerformanceWidget;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlVoiceToggleButton;
import net.kdt.pojavlaunch.customcontrols.buttons.ControlSubButton;
import net.kdt.pojavlaunch.customcontrols.handleview.ActionRow;
import net.kdt.pojavlaunch.customcontrols.handleview.ControlHandleView;
import net.kdt.pojavlaunch.customcontrols.handleview.EditControlSideDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class ControlLayout extends FrameLayout {
	protected CustomControls mLayout;
	/* Accessible when inside the game by ControlInterface implementations, cached for perf. */
	private MinecraftGLSurface mGameSurface = null;

	/* Cache to buttons for performance purposes */
	private List<ControlInterface> mButtons;
	private boolean mModifiable = false;
	private boolean mIsModified;
	private String editorSnapshot;
	private boolean mControlVisible = false;

	private EditControlSideDialog mControlDialog = null;
	private ControlHandleView mHandleView;
	private ControlButtonMenuListener mMenuListener;
	public ActionRow mActionRow = null;
	public String mLayoutFileName;
	private String loadedPath;
	private SmartInputProfiles inputProfiles;

	public void bindInputProfiles(androidx.lifecycle.LifecycleOwner owner, Runnable refreshMenu) {
		if (inputProfiles != null || loadedPath == null) return;
		inputProfiles = new SmartInputProfiles(this, loadedPath, refreshMenu);
		owner.getLifecycle().addObserver(inputProfiles);
	}

	public void observeInput(android.view.InputEvent event) {
		if (inputProfiles != null) inputProfiles.observe(event);
	}

	@Override public boolean dispatchTouchEvent(MotionEvent event) {
		if (inputProfiles != null) inputProfiles.onTouch(event);
		return super.dispatchTouchEvent(event);
	}

	public String loadedProfile() {
		return loadedPath;
	}

	void installProfile(CustomControls layout, String path) {
		CustomControls previous = mLayout;
		try {
			loadLayout(layout, true);
			updateLoadedFileName(path);
		} catch (RuntimeException error) {
			Log.w("ControlLayout", "Cannot switch input profile", error);
			if (previous == mLayout) return;
			mButtons = null;
			loadLayout(previous, true);
		}
		setControlVisible(mControlVisible);
	}

	public interface ProfileSelected {
		void onSelected(String path);
	}

	public ControlLayout(Context ctx) {
		super(ctx);
	}

	public ControlLayout(Context ctx, AttributeSet attrs) {
		super(ctx, attrs);
	}


	public void loadLayout(String jsonPath) throws IOException, JsonSyntaxException {
		CustomControls layout = LayoutConverter.loadAndConvertIfNecessary(jsonPath);
		if(layout != null) {
			loadLayout(layout);
			updateLoadedFileName(jsonPath);
			return;
		}

		throw new IOException("Unsupported control layout version");
	}

	public void loadLayout(CustomControls controlLayout) {
		loadLayout(controlLayout, false);
	}

	private void loadLayout(CustomControls controlLayout, boolean switching) {
		boolean sanitizedModified = false;
		if(controlLayout != null) {
			sanitizedModified = LayoutSanitizer.sanitizeLayout(controlLayout);
		}
		if(mActionRow == null){
			mActionRow = new ActionRow(getContext());
			addView(mActionRow);
		}

		removeAllButtons(switching);
		if(!switching && mLayout != null) {
			mLayout.mControlDataList = null;
			mLayout = null;
		}

		if (!switching) System.gc();
		mapTable.clear();

		// Cleanup buttons only when input layout is null
		if (controlLayout == null) return;

		mLayout = controlLayout;
		

		// Joystick(s) first, to workaround the touch dispatch
		for(ControlJoystickData joystick : mLayout.mJoystickDataList){
			addJoystickView(joystick);
		}

		//CONTROL BUTTON
		for (ControlData button : controlLayout.mControlDataList) {
			addControlView(button);
		}

		//CONTROL DRAWER
		for(ControlDrawerData drawerData : controlLayout.mDrawerDataList){
			ControlDrawer drawer = addDrawerView(drawerData);
			if(mModifiable) drawer.areButtonsVisible = true;
		}

		mLayout.scaledAt = LauncherPreferences.PREF_BUTTONSIZE;

		setModified(sanitizedModified);
		if (mModifiable) editorSnapshot = Tools.GLOBAL_GSON.toJson(mLayout);
		mButtons = null;
		getButtonChildren(); // Force refresh
	} // loadLayout

	//CONTROL BUTTON
	public void addControlButton(ControlData controlButton) {
		mLayout.mControlDataList.add(controlButton);
		addControlView(controlButton);
	}

	private void addControlView(ControlData controlButton) {
		final ControlInterface control = controlButton.isDeviceImageWidget()
				? new ControlDeviceImage(this, controlButton)
				: controlButton.isVoiceWidget()
				? new ControlVoiceToggleButton(this, controlButton)
				: controlButton.isPerformanceWidget()
				? new ControlPerformanceWidget(this, controlButton)
				: new ControlButton(this, controlButton);
		final View view = control.getControlView();

		if (!mModifiable) {
			view.setAlpha(control.getProperties().opacity);
			view.setFocusable(false);
			view.setFocusableInTouchMode(false);
		}
		addView(view);

		setModified(true);
	}

	// CONTROL DRAWER
	public void addDrawer(ControlDrawerData drawerData){
		mLayout.mDrawerDataList.add(drawerData);
		addDrawerView();
	}

	private void addDrawerView(){
		addDrawerView(null);
	}

	private ControlDrawer addDrawerView(ControlDrawerData drawerData){

		final ControlDrawer view = new ControlDrawer(this,drawerData == null ? mLayout.mDrawerDataList.get(mLayout.mDrawerDataList.size()-1) : drawerData);

		if (!mModifiable) {
			view.setAlpha(view.getProperties().opacity);
			view.setFocusable(false);
			view.setFocusableInTouchMode(false);
		}
		addView(view);
		//CONTROL SUB BUTTON
		for (ControlData subButton : view.getDrawerData().buttonProperties) {
			addSubView(view, subButton);
		}

		setModified(true);
		return view;
	}

	//CONTROL SUB-BUTTON
	public void addSubButton(ControlDrawer drawer, ControlData controlButton){
		//Yep there isn't much here
		drawer.getDrawerData().buttonProperties.add(controlButton);
		addSubView(drawer, drawer.getDrawerData().buttonProperties.get(drawer.getDrawerData().buttonProperties.size()-1 ));
	}

	private void addSubView(ControlDrawer drawer, ControlData controlButton){
		final ControlSubButton view = new ControlSubButton(this, controlButton, drawer);

		if (!mModifiable) {
			view.setAlpha(view.getProperties().opacity);
			view.setFocusable(false);
			view.setFocusableInTouchMode(false);
		}else{
			view.setVisible(true);
		}

		addView(view);
		drawer.addButton(view);


		setModified(true);
	}

	// JOYSTICK BUTTON
	public void addJoystickButton(ControlJoystickData data){
		mLayout.mJoystickDataList.add(data);
		addJoystickView(data);
	}

	private void addJoystickView(ControlJoystickData data){
		ControlJoystick view = new ControlJoystick(this, data);

		if (!mModifiable) {
			view.setAlpha(view.getProperties().opacity);
			view.setFocusable(false);
			view.setFocusableInTouchMode(false);
		}
		addView(view);

	}


	private void removeAllButtons(boolean switching) {
		for(ControlInterface button : getButtonChildren()){
			removeView(button.getControlView());
		}

		if (!switching) System.gc();
		//i wanna be sure that all the removed Views will be removed after a reload
		//because if frames will slowly go down after many control changes it will be warm and bad
	}

	public void saveLayout(String path) throws Exception {
		mLayout.save(path);
		if (mModifiable) editorSnapshot = Tools.GLOBAL_GSON.toJson(mLayout);
		setModified(false);
	}

	public void toggleControlVisible(){
		mControlVisible = !mControlVisible;
		setControlVisible(mControlVisible);
	}

	public float getLayoutScale(){
		return mLayout.scaledAt;
	}

	public CustomControls getLayout(){
		return mLayout;
	}

	public void setControlVisible(boolean isVisible) {
		if (mModifiable) return; // Not using on custom controls activity

		mControlVisible = isVisible;
		for(ControlInterface button : getButtonChildren()){
			button.setVisible(((button.getProperties().displayInGame && isGrabbing()) || (button.getProperties().displayInMenu && !isGrabbing())) && isVisible);
		}
	}

	public void setModifiable(boolean isModifiable) {
		if (isModifiable && !mModifiable) editorSnapshot = Tools.GLOBAL_GSON.toJson(mLayout);
		if (!isModifiable) editorSnapshot = null;
		if(!isModifiable && mModifiable){
			removeEditWindow();
		}
		mModifiable = isModifiable;
		if (!isModifiable && inputProfiles != null) inputProfiles.editorClosed();
		if(isModifiable){
			// In edit mode, all controls have to be shown
			for(ControlInterface button : getButtonChildren()){
				button.setVisible(true);
			}
		}
	}

	public boolean getModifiable(){
		return mModifiable;
	}

	public void setModified(boolean isModified) {
		mIsModified = isModified;
	}

    private volatile int replayRevision;

    @Override @androidx.annotation.RequiresApi(26)
    public void onDescendantInvalidated(View child, View target) {
        // A TextureView also invalidates this layout on every Minecraft frame.
        if (child instanceof ControlInterface) replayRevision++;
        super.onDescendantInvalidated(child, target);
    }

    public int replayRevision() {
        return replayRevision;
    }

    // Only draw touch controls, never the menu, keyboard or the game surface itself.
    public void drawReplayControls(android.graphics.Canvas target) {
        if (getModifiable() || getWidth() == 0 || getHeight() == 0 || !isShown()) return;
        int state = target.save();
        try {
            target.scale((float) target.getWidth() / getWidth(), (float) target.getHeight() / getHeight());
            long time = getDrawingTime();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child instanceof ControlInterface && child.getVisibility() == VISIBLE && child.getAlpha() > 0) {
                    drawChild(target, child, time);
                }
            }
        } finally {
            target.restoreToCount(state);
        }
    }

	public List<ControlInterface> getButtonChildren(){
		if(mModifiable || mButtons == null){
			mButtons = new ArrayList<>();
			for(int i=0; i<getChildCount(); ++i){
				View v = getChildAt(i);
				if(v instanceof ControlInterface)
					mButtons.add(((ControlInterface) v));
			}
		}

		return mButtons;
	}

	public void refreshControlButtonPositions(){
		for(ControlInterface button : getButtonChildren()){
			button.setDynamicX(button.getProperties().dynamicX);
			button.setDynamicY(button.getProperties().dynamicY);
		}
	}

    @Override
    public void onViewRemoved(View child) {
        super.onViewRemoved(child);
        if(child instanceof ControlInterface && mControlDialog != null){
			mControlDialog.disappearColor();
            mControlDialog.disappear(false);
        }
    }

    /**
	 * Load the layout if needed, and pass down the burden of filling values
	 * to the button at hand.
	 */
	public void editControlButton(ControlInterface button){
		if(mControlDialog == null){
			// When the panel is null, it needs to inflate first.
			// So inflate it, then process it on the next frame
			mControlDialog = new EditControlSideDialog(getContext(), this);
			post(() -> editControlButton(button));
			return;
		}

		mControlDialog.internalChanges = true;
		mControlDialog.setCurrentlyEditedButton(button);

		mControlDialog.appear(button.getControlView().getX() + button.getControlView().getWidth()/2f < currentDisplayMetrics.widthPixels/2f);
		button.loadEditValues(mControlDialog);

		mControlDialog.internalChanges = false;

		mControlDialog.disappearColor();

		if(mHandleView == null){
			mHandleView = new ControlHandleView(getContext());
			addView(mHandleView);
		}
		mHandleView.setControlButton(button);

		//mHandleView.show();
	}

	/** Swap the panel if the button position requires it */
	public void adaptPanelPosition(){
		if(mControlDialog != null) mControlDialog.adaptPanelPosition();
	}


	final HashMap<View, ControlInterface> mapTable = new HashMap<>();

	//While this is called onTouch, this should only be called from a ControlButton.
	public void onTouch(View v, MotionEvent ev) {
		ControlInterface lastControlButton = mapTable.get(v);

		// Map location to screen coordinates
		ev.offsetLocation(v.getX(), v.getY());


		//Check if the action is cancelling, reset the lastControl button associated to the view
		if (ev.getActionMasked() == MotionEvent.ACTION_UP
				|| ev.getActionMasked() == MotionEvent.ACTION_CANCEL
				|| ev.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
			if (lastControlButton != null) lastControlButton.sendKeyPresses(false);
			mapTable.put(v, null);
			return;
		}

		if (ev.getActionMasked() != MotionEvent.ACTION_MOVE) return;


		//Optimization pass to avoid looking at all children again
		if (lastControlButton != null) {
			System.out.println("last control button check" + ev.getX() + "-" + ev.getY() + "-" + lastControlButton.getControlView().getX() + "-" + lastControlButton.getControlView().getY());
			if (ev.getX() > lastControlButton.getControlView().getX()
					&& ev.getX() < lastControlButton.getControlView().getX() + lastControlButton.getControlView().getWidth()
					&& ev.getY() > lastControlButton.getControlView().getY()
					&& ev.getY() < lastControlButton.getControlView().getY() + lastControlButton.getControlView().getHeight()) {
				return;
			}
		}

		//Release last keys
		if (lastControlButton != null) lastControlButton.sendKeyPresses(false);
		mapTable.remove(v);

		// Update the state of all swipeable buttons
		for (ControlInterface button : getButtonChildren()) {
			if (!button.getProperties().isSwipeable) continue;

			if (ev.getX() > button.getControlView().getX()
					&& ev.getX() < button.getControlView().getX() + button.getControlView().getWidth()
					&& ev.getY() > button.getControlView().getY()
					&& ev.getY() < button.getControlView().getY() + button.getControlView().getHeight()) {

				//Press the new key
				if (!button.equals(lastControlButton)) {
					button.sendKeyPresses(true);
					mapTable.put(v, button);
					return;
				}

			}
		}
	}

	@SuppressLint("ClickableViewAccessibility")
	@Override
	public boolean onTouchEvent(MotionEvent event) {
		if (!mModifiable || event.getActionMasked() != MotionEvent.ACTION_UP || mControlDialog == null)
			return true;

		// hideSoftInputFromWindow reports that a request was sent, not whether the IME was open.
		WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(this);
		if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) {
			Tools.hideKeyboard(this);
		} else if (mControlDialog.disappearLayer()) {
			if (mActionRow != null) mActionRow.setFollowedButton(null);
			if (mHandleView != null) mHandleView.hide();
		}
		return true;
	}

	public void removeEditWindow() {
		InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);

		// When the input window cannot be hidden, it returns false
		imm.hideSoftInputFromWindow(getWindowToken(), 0);
		if(mControlDialog != null) {
			mControlDialog.disappearColor();
			mControlDialog.disappear(true);
		}

		if(mActionRow != null) mActionRow.setFollowedButton(null);
		if(mHandleView != null) mHandleView.hide();
	}

	public void save(String path){
		try {
			mLayout.save(path);
		} catch (IOException e) {Log.e("ControlLayout", "Failed to save the layout at:" + path);}
	}


	public boolean hasMenuButton() {
		for(ControlInterface controlInterface : getButtonChildren()){
			for (int keycode : controlInterface.getProperties().keycodes) {
				if (keycode == ControlData.SPECIALBTN_MENU) return true;
			}
		}
		return false;
	}

	public void setMenuListener(ControlButtonMenuListener menuListener) {
		this.mMenuListener = menuListener;
	}

	public void notifyAppMenu() {
		if(mMenuListener != null) mMenuListener.onClickedMenu();
	}

	/** Cached getter for perf purposes */
	public MinecraftGLSurface getGameSurface(){
		if(mGameSurface == null){
			mGameSurface = findViewById(R.id.main_game_render_view);
		}
		return mGameSurface;
	}

	private boolean hasPendingChanges() {
		// Dragging a control can change its coordinates without calling setModified.
		return mIsModified || (editorSnapshot != null && !editorSnapshot.equals(Tools.GLOBAL_GSON.toJson(mLayout)));
	}

	public void askToExit(EditorExitable editorExitable) {
		if(hasPendingChanges()) {
			openSaveDialog(editorExitable);
		}else{
			openExitDialog(editorExitable);
		}
	}

	public void updateLoadedFileName(String path) {
		loadedPath = path;
		path = path.replace(Tools.CTRLMAP_PATH, ".");
		path = path.substring(0, path.length() - 5);
		mLayoutFileName = path;
	}

	public String saveToDirectory(String name) throws Exception{
		String jsonPath = Tools.CTRLMAP_PATH + "/" + name + ".json";
		saveLayout(jsonPath);
		return jsonPath;
	}

	class OnClickExitListener implements View.OnClickListener {
		private final AlertDialog mDialog;
		private final EditText mEditText;
		private final EditorExitable mListener;

		public OnClickExitListener(AlertDialog mDialog, EditText mEditText, EditorExitable mListener) {
			this.mDialog = mDialog;
			this.mEditText = mEditText;
			this.mListener = mListener;
		}

		@Override
		public void onClick(View v) {
			Context context = v.getContext();
			if (mEditText.getText().toString().isEmpty()) {
				mEditText.setError(context.getString(R.string.global_error_field_empty));
				return;
			}
			try {
				String jsonPath = saveToDirectory(mEditText.getText().toString());
				Toast.makeText(context, context.getString(R.string.global_save) + ": " + jsonPath, Toast.LENGTH_SHORT).show();
				mDialog.dismiss();
				if(mListener != null) mListener.exitEditor();
			} catch (Throwable th) {
				Tools.showError(context, th, mListener != null);
			}
		}
	}

	public void openSaveDialog(EditorExitable editorExitable) {
		final Context context = getContext();
		final EditText edit = new EditText(context);
		edit.setSingleLine();
		edit.setText(mLayoutFileName);

		AlertDialog.Builder builder = new AlertDialog.Builder(context, R.style.BattlyDialog);
		builder.setTitle(R.string.global_save);
		builder.setView(LauncherUi.dialogField(edit));
		builder.setPositiveButton(android.R.string.ok, null);
		builder.setNegativeButton(android.R.string.cancel, null);
		if(editorExitable != null) builder.setNeutralButton(R.string.global_save_and_exit, null);
		final AlertDialog dialog = builder.create();
		dialog.setOnShowListener(dialogInterface -> {
			Tools.styleDialog(dialog);
			dialog.getButton(AlertDialog.BUTTON_POSITIVE)
					.setOnClickListener(new OnClickExitListener(dialog, edit, null));
			if(editorExitable != null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
					.setOnClickListener(new OnClickExitListener(dialog, edit, editorExitable));
		});
		dialog.show();
	}

	public void openProfiles(ProfileSelected selected) {
		File[] files = ControlProfiles.list(new File(Tools.CTRLMAP_PATH));
		String[] names = new String[files.length];
		int current = -1;
		for (int i = 0; i < files.length; i++) {
			String name = files[i].getName();
			names[i] = name.substring(0, name.length() - 5);
			if (files[i].getAbsolutePath().equals(loadedPath)) current = i;
		}
		AlertDialog.Builder builder = Tools.createStyledDialogBuilder(getContext())
				.setTitle(R.string.touch_profiles)
				.setSingleChoiceItems(names, current, (dialog, index) -> {
					dialog.dismiss();
					selectProfile(files[index], selected);
				})
				.setNegativeButton(android.R.string.cancel, null);
		if (mLayout != null) builder.setPositiveButton(R.string.touch_profile_copy,
				(dialog, which) -> copyProfile(selected));
		Tools.showStyledDialog(builder);
	}

	public void selectProfile(File file, ProfileSelected selected) {
		String path = file.getAbsolutePath();
		Runnable switchTo = () -> {
			try {
				if (!path.equals(loadedPath)) {
					loadLayout(path);
					if (!mModifiable) setControlVisible(mControlVisible);
				}
				if (inputProfiles != null && !mModifiable) inputProfiles.manualSelection(path);
				selected.onSelected(path);
			} catch (IOException | RuntimeException error) {
				Tools.showError(getContext(), error);
			}
		};
		if (mModifiable && !path.equals(loadedPath) && hasPendingChanges()) {
			Tools.showStyledDialog(Tools.createStyledDialogBuilder(getContext())
					.setMessage(R.string.touch_profile_unsaved)
					.setPositiveButton(R.string.global_save, (d, w) -> {
						try {
							saveLayout(loadedPath);
							switchTo.run();
						} catch (Exception error) { Tools.showError(getContext(), error); }
					})
					.setNegativeButton(android.R.string.cancel, null)
					.setNeutralButton(R.string.touch_profile_discard, (d, w) -> switchTo.run()));
		} else switchTo.run();
	}

	private void copyProfile(ProfileSelected selected) {
		EditText name = new EditText(getContext());
		name.setSingleLine();
		name.setHint(R.string.content_profile_name);
		AlertDialog dialog = Tools.showStyledDialog(Tools.createStyledDialogBuilder(getContext())
				.setTitle(R.string.touch_profile_copy).setView(LauncherUi.dialogField(name))
				.setNegativeButton(android.R.string.cancel, null)
				.setPositiveButton(R.string.global_save, null));
		dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
			try {
				File file = ControlProfiles.reserve(new File(Tools.CTRLMAP_PATH), name.getText().toString());
				if (file == null) {
					name.setError(getContext().getString(R.string.import_control_invalid_name));
					return;
				}
				try {
					saveLayout(file.getAbsolutePath());
				} catch (Exception error) {
					file.delete();
					throw error;
				}
				updateLoadedFileName(file.getAbsolutePath());
				dialog.dismiss();
				if (inputProfiles != null && !mModifiable) inputProfiles.manualSelection(loadedPath);
				selected.onSelected(loadedPath);
			} catch (Exception error) { Tools.showError(getContext(), error); }
		});
	}

	public void openLoadDialog() {
		AlertDialog.Builder builder = new AlertDialog.Builder(getContext(), R.style.BattlyDialog);
		builder.setTitle(R.string.global_load);
		builder.setPositiveButton(android.R.string.cancel, null);

		final AlertDialog dialog = builder.create();
		Tools.styleDialog(dialog);
		FileListView flv = new FileListView(dialog, "json");
		configureControlPicker(flv);
		flv.setFileSelectedListener(new FileSelectedListener(){

			@Override
			public void onFileSelected(File file, String path) {
				try {
					loadLayout(path);
				}catch (IOException e) {
					Tools.showError(getContext(), e);
				}
				dialog.dismiss();
			}
		});
		dialog.setView(flv);
		dialog.show();
	}

	public void openSetDefaultDialog() {
		AlertDialog.Builder builder = new AlertDialog.Builder(getContext(), R.style.BattlyDialog);
		builder.setTitle(R.string.customctrl_selectdefault);
		builder.setPositiveButton(android.R.string.cancel, null);

		final AlertDialog dialog = builder.create();
		Tools.styleDialog(dialog);
		FileListView flv = new FileListView(dialog, "json");
		configureControlPicker(flv);
		flv.setFileSelectedListener(new FileSelectedListener(){

			@Override
			public void onFileSelected(File file, String path) {
				try {
					LauncherPreferences.DEFAULT_PREF.edit().putString("defaultCtrl", path).apply();
					LauncherPreferences.PREF_DEFAULTCTRL_PATH = path;loadLayout(path);
				}catch (IOException|JsonSyntaxException e) {
					Tools.showError(getContext(), e);
				}
				dialog.dismiss();
			}
		});
		dialog.setView(flv);
		dialog.show();
	}

	private void configureControlPicker(FileListView fileListView) {
		File controlMapDir = new File(Tools.CTRLMAP_PATH);
		fileListView.lockPathAt(controlMapDir);
	}

	public void openExitDialog(EditorExitable exitListener) {
		AlertDialog.Builder builder = new AlertDialog.Builder(getContext(), R.style.BattlyDialog);
		builder.setTitle(R.string.customctrl_editor_exit_title);
		builder.setMessage(R.string.customctrl_editor_exit_msg);
		builder.setPositiveButton(R.string.global_yes, (d,w)->exitListener.exitEditor());
		builder.setNegativeButton(R.string.global_no, (d,w)->{});
		Tools.showStyledDialog(builder);
	}

	public boolean areControlVisible(){
		return mControlVisible;
	}
}
