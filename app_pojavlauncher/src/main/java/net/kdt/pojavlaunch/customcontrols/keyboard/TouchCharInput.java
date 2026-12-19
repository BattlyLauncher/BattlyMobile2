package net.kdt.pojavlaunch.customcontrols.keyboard;


import static android.content.Context.INPUT_METHOD_SERVICE;

import android.content.Context;
import android.text.Editable;
import android.text.Selection;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import net.kdt.pojavlaunch.MinecraftGLSurface;
import net.kdt.pojavlaunch.R;

import org.libsdl.app.SDLActivity;

/**
 * This class is intended for sending characters used in chat via the virtual keyboard
 */
public class TouchCharInput extends androidx.appcompat.widget.AppCompatEditText {
    public static final String TEXT_FILLER = "                              ";
    public TouchCharInput(@NonNull Context context) {
        this(context, null);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, R.attr.editTextStyle);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }


    private boolean mIsDoingInternalChanges = false;
    private final GameInputPreview mPreview = new GameInputPreview(this);
    private CharacterSenderStrategy mCharacterSender;

    // Both the SDL editor and the input preview can be siblings of an ancestor.
    // Removing either during ViewGroup.dispatchWindowFocusChanged breaks its traversal.
    private final Runnable disableAfterFocusLoss = () -> {
        if (isAttachedToWindow() && !hasWindowFocus()) disable();
    };

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        removeCallbacks(disableAfterFocusLoss);
        if (!hasWindowFocus) post(disableAfterFocusLoss);
    }

    /**
     * Intercepts the back key to disable focus
     * Does not affect the rest of the activity.
     */
    @Override
    public boolean onKeyPreIme(final int keyCode, final KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && isEnabled()
                && !event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)
                && !event.isFromSource(android.view.InputDevice.SOURCE_MOUSE_RELATIVE)) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
                disable();
            }
            return true;
        }
        return super.onKeyPreIme(keyCode, event);
    }


    /**
     * Toggle on and off the soft keyboard, depending of the state
     */
    public void switchKeyboardState(){
        if (MinecraftGLSurface.isSdlInputBridgeEnabled()) {
            if (SDLActivity.isSDLEditKeyboardActive()) {
                SDLActivity.disableSDLEditKeyboard();
            } else {
                SDLActivity.enableSDLEditKeyboard();
            }
            return;
        }
        // Allow, regardless of whether or not a hardware keyboard is declared
        if(hasFocus()){
            clear();
            disable();
        }else{
            showKeyboard();
        }
    }

    /** Idempotent opening: repeated game focus notifications must not toggle the editor off. */
    public void showKeyboard() {
        boolean alreadyFocused = isEnabled() && hasFocus();
        enable();
        post(() -> {
            if (!isEnabled() || !hasWindowFocus()) return;
            requestFocus();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) return;
            if (!alreadyFocused) imm.restartInput(this);
            if (!imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)) {
                postDelayed(() -> {
                    if (isEnabled() && hasWindowFocus()) {
                        requestFocus();
                        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
                    }
                }, 100L);
            }
        });
    }


    /**
     * Clear the EditText from any leftover inputs
     * It does not affect the in-game input
     */
    public void clear(){
        mIsDoingInternalChanges = true;
        // Edit the Editable directly as it doesn't affect the state
        // of the TextView.
        Editable editable = getEditableText();
        editable.clear();
        //Braille space, doesn't trigger keyboard auto-complete
        editable.append(TEXT_FILLER);
        Selection.setSelection(editable, TEXT_FILLER.length());
        mIsDoingInternalChanges = false;
        mPreview.close();
    }

    /** Regain ability to exist, take focus and have some text being input */
    public void enable(){
        if (MinecraftGLSurface.isSdlInputBridgeEnabled()) {
            SDLActivity.enableSDLEditKeyboard();
            return;
        }
        setEnabled(true);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setVisibility(VISIBLE);
        requestFocus();
    }

    /** Lose ability to exist, take focus and have some text being input */
    public void disable(){
        boolean restoreFocus = hasFocus() && hasWindowFocus();
        if (MinecraftGLSurface.isSdlInputBridgeEnabled()) {
            SDLActivity.disableSDLEditKeyboard();
        }
        clear();
        setVisibility(GONE);
        clearFocus();
        setEnabled(false);
        if (restoreFocus) {
            android.view.View game = getRootView().findViewById(R.id.main_game_render_view);
            if (game != null) game.requestFocus();
        }
    }

    /** Send the enter key. */
    private void sendEnter(){
        if (mCharacterSender != null) mCharacterSender.sendEnter();
        clear();
    }

    /** Just sets the char sender that should be used. */
    public void setCharacterSender(CharacterSenderStrategy characterSender){
        mCharacterSender = characterSender;
    }

    /** This function deals with anything that has to be executed when the constructor is called */
    private void setup(){
        // Using TextWatcher instead of overriding onTextChanged because some Huawei firmware
        // calls setText in constructor, causing havoc for our listener
        addTextChangedListener(new InputTextWatcher());
        setOnEditorActionListener((textView, i, keyEvent) -> {
            sendEnter();
            clear();
            disable();
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(getWindowToken(), 0);
            return true;
        });
        clear();
        disable();
    }
    private class InputTextWatcher implements android.text.TextWatcher {
        @Override
        public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {

        }

        /**
         * We take the new chars, and send them to the game.
         * If less chars are present, remove some.
         * The text is always cleaned up.
         */
        @Override
        public void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
            if(mIsDoingInternalChanges) return;
            if(mCharacterSender != null){
                for(int i=0; i < lengthBefore; ++i){
                    mCharacterSender.sendBackspace();
                }

                if (lengthAfter > 0) {
                    mCharacterSender.sendText(text.subSequence(start, start + lengthAfter));
                }
            }
        }

        @Override
        public void afterTextChanged(Editable editable) {
            if(mIsDoingInternalChanges) return;
            // Moved from onTextChanged because "It is an error to attempt to make changes to s from this callback."
            // reference: https://developer.android.com/reference/android/text/TextWatcher#onTextChanged(java.lang.CharSequence,%20int,%20int,%20int)
            if (editable.length() < 1) clear();
            else {
                int start = 0;
                while (start < editable.length() && start < TEXT_FILLER.length()
                        && editable.charAt(start) == ' ') start++;
                mPreview.update(editable.subSequence(start, editable.length()));
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(disableAfterFocusLoss);
        mPreview.close();
        super.onDetachedFromWindow();
    }
}
