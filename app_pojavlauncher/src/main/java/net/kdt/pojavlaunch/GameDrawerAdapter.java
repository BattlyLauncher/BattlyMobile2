package net.kdt.pojavlaunch;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.util.Arrays;

final class GameDrawerAdapter extends ArrayAdapter<String> {
    // Keep the original action IDs when rearranging the localized menu.
    private static final int[] GAME_ORDER = {3, 8, 9, 5, 4, 7, 2, 6, 1, 0};
    private static final int[] GAME_ICONS = {
            R.drawable.ic_battly_power, R.drawable.ic_battly_logs_line,
            R.drawable.ic_battly_keyboard_line, R.drawable.bui_sliders_horizontal,
            R.drawable.bui_gamepad_2, R.drawable.bui_globe,
            R.drawable.bui_settings, R.drawable.bui_layers,
            R.drawable.bui_history, R.drawable.bui_cpu
    };
    private static final int[] EDITOR_ICONS = {
            R.drawable.ic_add, R.drawable.bui_layers, R.drawable.bui_gamepad_2,
            R.drawable.bui_cpu, R.drawable.ic_battly_mic, R.drawable.ic_battly_headphones,
            R.drawable.bui_monitor, R.drawable.bui_folder_open, R.drawable.bui_hard_drive,
            R.drawable.bui_check, R.drawable.bui_external_link
    };

    private final boolean editor;

    static GameDrawerAdapter game(Context context) {
        String[] base = context.getResources().getStringArray(R.array.menu_ingame);
        String[] labels = Arrays.copyOf(base, base.length + 4);
        labels[base.length] = context.getString(R.string.game_settings_handle);
        labels[base.length + 1] = context.getString(R.string.touch_profiles);
        labels[base.length + 2] = context.getString(R.string.replay_title);
        labels[base.length + 3] = context.getString(R.string.performance_center_title);
        String[] ordered = new String[GAME_ORDER.length];
        for (int i = 0; i < ordered.length; i++) ordered[i] = labels[GAME_ORDER[i]];
        return new GameDrawerAdapter(context, ordered, false);
    }

    static GameDrawerAdapter editor(Context context) {
        return new GameDrawerAdapter(context, context.getResources().getStringArray(R.array.menu_customcontrol), true);
    }

    private GameDrawerAdapter(Context context, String[] titles, boolean editor) {
        super(context, 0, titles);
        this.editor = editor;
    }

    @Override
    public long getItemId(int position) {
        return editor ? position : GAME_ORDER[position];
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return !editor && getItemId(position) == 0 ? 1 : 0;
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        Context context = getContext();
        boolean danger = getItemViewType(position) == 1;
        TextView row = (TextView) convertView;
        if (row == null) {
            row = LauncherUi.label(context, "", 14, danger ? 0xFFFF9DA7 : 0xFFF3F7F9);
            row.setMaxLines(Integer.MAX_VALUE);
            row.setEllipsize(null);
            row.setMinimumHeight(LauncherUi.dp(context, 48));
            int horizontal = LauncherUi.dp(context, 12);
            int vertical = LauncherUi.dp(context, 7);
            row.setPaddingRelative(horizontal, vertical, horizontal, vertical);
            row.setCompoundDrawablePadding(horizontal);
            row.setBackground(LauncherUi.shape(context, danger ? 0xFF322128 : 0xFF19252C,
                    danger ? 0xFF633640 : 0, 7));
            LauncherMotion.press(row);
        }
        int action = (int) getItemId(position);
        int icon = editor ? EDITOR_ICONS[action] : GAME_ICONS[action];
        row.setText(getItem(position));
        row.setCompoundDrawablesRelative(
                LauncherUi.icon(context, icon, 20, danger ? 0xFFFF9DA7 : LauncherUi.MINT), null,
                editor || danger ? null : LauncherUi.icon(context, R.drawable.bui_chevron_right, 16, 0xFF93A8B1), null);
        return row;
    }
}
