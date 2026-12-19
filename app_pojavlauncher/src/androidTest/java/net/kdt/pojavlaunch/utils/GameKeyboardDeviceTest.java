package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.ViewGroup;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.customcontrols.keyboard.GameKeyboardPreferences;
import net.kdt.pojavlaunch.customcontrols.keyboard.TouchCharInput;
import net.kdt.pojavlaunch.customcontrols.keyboard.CharacterSenderStrategy;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameKeyboardDeviceTest {
    @Test public void regainingWindowFocusDoesNotDisableEditor() {
        android.app.Instrumentation i = InstrumentationRegistry.getInstrumentation();
        Activity activity = i.startActivitySync(new Intent(i.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        i.runOnMainSync(() -> {
            TouchCharInput input = new TouchCharInput(activity);
            StringBuilder typed = new StringBuilder();
            input.setCharacterSender(new CharacterSenderStrategy() {
                public void sendBackspace() { if (typed.length() > 0) typed.deleteCharAt(typed.length() - 1); }
                public void sendEnter() {}
                public void sendChar(char character) { typed.append(character); }
            });
            input.enable();
            input.onWindowFocusChanged(true);
            assertTrue(input.isEnabled());
            assertTrue(input.isFocusableInTouchMode());
            android.view.inputmethod.InputConnection ic = input.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
            assertNotNull(ic);
            assertTrue(ic.commitText("abc", 1));
            assertEquals("abc", typed.toString());
            assertTrue(ic.deleteSurroundingText(1, 0));
            assertEquals("ab", typed.toString());
            assertTrue(ic.deleteSurroundingTextInCodePoints(1, 0));
            assertEquals("a", typed.toString());
        });
        i.runOnMainSync(activity::finish);
    }

    @Test public void menuFocusLossDefersEditorRemovalAndCancelsOnReturn() {
        android.app.Instrumentation i = InstrumentationRegistry.getInstrumentation();
        Activity activity = i.startActivitySync(new Intent(i.getTargetContext(), LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        // Simulate the game's focus without opening a system keyboard or switching apps.
        class GameInput extends TouchCharInput {
            boolean focused = true;
            GameInput() { super(activity); }
            @Override public boolean hasWindowFocus() { return focused; }
            void focus(boolean value) {
                focused = value;
                dispatchWindowFocusChanged(value);
            }
        }
        GameInput[] editor = new GameInput[1];
        try {
            i.runOnMainSync(() -> {
                GameInput input = editor[0] = new GameInput();
                activity.addContentView(input, new ViewGroup.LayoutParams(1, 1));
                input.enable();
                input.focus(false);
                assertTrue("Cannot tear down views during focus dispatch", input.isEnabled());
                input.focus(true);
            });
            i.runOnMainSync(() -> {
                assertTrue("Stale callback closed the editor", editor[0].isEnabled());
                editor[0].focus(false);
                assertTrue(editor[0].isEnabled());
            });
            i.runOnMainSync(() -> assertFalse("Menu must dismiss the editor", editor[0].isEnabled()));
        } finally {
            i.runOnMainSync(activity::finish);
        }
    }

    @Test public void automaticKeyboardPreferenceDefaultsOnAndCanBeDisabled() {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean existed = prefs.contains(GameKeyboardPreferences.AUTO_OPEN);
        boolean previous = prefs.getBoolean(GameKeyboardPreferences.AUTO_OPEN, true);
        try {
            prefs.edit().remove(GameKeyboardPreferences.AUTO_OPEN).commit();
            assertTrue(GameKeyboardPreferences.autoOpen(context));
            prefs.edit().putBoolean(GameKeyboardPreferences.AUTO_OPEN, false).commit();
            assertFalse(GameKeyboardPreferences.autoOpen(context));
        } finally {
            SharedPreferences.Editor editor = prefs.edit();
            if (existed) editor.putBoolean(GameKeyboardPreferences.AUTO_OPEN, previous);
            else editor.remove(GameKeyboardPreferences.AUTO_OPEN);
            editor.commit();
        }
    }
}
