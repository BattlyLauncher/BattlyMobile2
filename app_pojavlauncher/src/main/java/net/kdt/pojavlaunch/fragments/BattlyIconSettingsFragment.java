package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.BattlyAppIconManager;
import net.kdt.pojavlaunch.utils.BattlyAppIconManager.IconOption;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.LauncherUi;

public class BattlyIconSettingsFragment extends Fragment {
    public static final String TAG = "BattlyIconSettingsFragment";

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        GridView grid = new GridView(context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = (int) (MeasureSpec.getSize(widthSpec) / getResources().getDisplayMetrics().density);
                int columns = width >= 528 ? 6 : width >= 352 ? 4 : width >= 264 ? 3 : 2;
                setNumColumns(columns);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        int gap = LauncherUi.dp(context, 6);
        grid.setPadding(gap, gap, gap, gap * 2);
        grid.setHorizontalSpacing(gap);
        grid.setVerticalSpacing(gap);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setContentDescription(getString(R.string.battly_plus_app_icon_desc));
        IconAdapter icons = new IconAdapter(context);
        grid.setAdapter(icons);
        BattlyPlusManager.refreshAsync(context, null);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            IconOption icon = icons.getItem(position);
            if (icon.id.equals(icons.selected)) return;
            if (!BattlyAppIconManager.ICON_DEFAULT.equals(icon.id) && !BattlyPlusManager.isPlus(context)) {
                Toast.makeText(context, R.string.battly_plus_required, Toast.LENGTH_SHORT).show();
                return;
            }
            if (!BattlyAppIconManager.applyIcon(context, icon.id)) {
                Toast.makeText(context, R.string.global_error, Toast.LENGTH_SHORT).show();
                return;
            }
            icons.selected = icon.id;
            icons.notifyDataSetChanged();
            Toast.makeText(context, R.string.battly_plus_app_icon_applied, Toast.LENGTH_SHORT).show();
        });
        return grid;
    }

    private static final class IconAdapter extends BaseAdapter {
        private final IconOption[] options = BattlyAppIconManager.getOptions();
        private String selected;

        IconAdapter(Context context) {
            selected = BattlyAppIconManager.getSelectedIconId(context);
        }

        @Override public int getCount() { return options.length; }
        @Override public IconOption getItem(int position) { return options[position]; }
        @Override public long getItemId(int position) { return getItem(position).iconRes; }

        @Override public View getView(int position, View view, ViewGroup parent) {
            Context c = parent.getContext();
            if (view == null) {
                view = LayoutInflater.from(c).inflate(R.layout.item_battly_app_icon, parent, false);
            }
            IconOption option = getItem(position);
            boolean active = option.id.equals(selected);
            ImageView preview = view.findViewById(R.id.icon_preview);
            preview.setImageResource(option.iconRes);
            TextView title = view.findViewById(R.id.icon_caption);
            title.setText(option.titleRes);
            title.setTextColor(active ? LauncherUi.MINT : LauncherUi.MUTED);
            view.findViewById(R.id.icon_check).setVisibility(active ? View.VISIBLE : View.GONE);
            view.setBackground(active ? LauncherUi.shape(c, 0x1292efd2, LauncherUi.MINT, 8) : null);
            return view;
        }
    }
}
