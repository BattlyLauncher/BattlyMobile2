package org.libsdl.app;

import android.content.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/* This is a fake invisible editor view that receives the input and defines the
 * pan&scan region
 */
public class SDLDummyEdit extends View implements View.OnKeyListener
{
    InputConnection ic;
    int input_type;
    private final net.kdt.pojavlaunch.customcontrols.keyboard.GameInputPreview preview;

    SDLDummyEdit(Context context) {
        super(context);
        preview = new net.kdt.pojavlaunch.customcontrols.keyboard.GameInputPreview(this);
        setFocusableInTouchMode(true);
        setFocusable(true);
        setOnKeyListener(this);
    }

    void setInputType(int input_type) {
        this.input_type = input_type;
        if (isPassword()) preview.close();
    }

    private boolean isPassword() {
        int variant = input_type & InputType.TYPE_MASK_VARIATION;
        if ((input_type & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER) {
            return variant == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return variant == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variant == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variant == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }

    @Override
    protected void onDetachedFromWindow() {
        preview.close();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onCheckIsTextEditor() {
        return true;
    }

    @Override
    public boolean onKey(View v, int keyCode, KeyEvent event) {
        if (!SdlImeController.isTextInputAccepted()) {
            SdlImeController.requestHide(SdlImeController.Source.BACK);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENTER) {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    || event.getAction() == KeyEvent.ACTION_UP) {
                SDLActivity.submitSoftReturnKey();
            }
            return true;
        }
        return SDLActivity.handleKeyEvent(v, keyCode, event, ic);
    }

    //
    @Override
    public boolean onKeyPreIme (int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && SdlImeController.isKeyboardActive()
                && !event.isFromSource(android.view.InputDevice.SOURCE_MOUSE)
                && !event.isFromSource(android.view.InputDevice.SOURCE_MOUSE_RELATIVE)) {
            // Dismiss only the IME. Passing Back to MainActivity also sends Escape,
            // and stopping SDL text input would discard subsequent hardware text.
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                SdlImeController.requestHide(SdlImeController.Source.BACK);
            }
            return true;
        }
        return super.onKeyPreIme(keyCode, event);
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        preview.close();
        SDLInputConnection connection = new SDLInputConnection(this, true);
        ic = connection;
        connection.mEditText.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(android.text.Editable editable) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (ic == connection && !isPassword()) preview.update(s);
            }
        });

        outAttrs.inputType = input_type;
        outAttrs.imeOptions = EditorInfo.IME_ACTION_SEND |
                              EditorInfo.IME_FLAG_NO_EXTRACT_UI |
                              EditorInfo.IME_FLAG_NO_FULLSCREEN /* API 11 */;

        return ic;
    }
}

