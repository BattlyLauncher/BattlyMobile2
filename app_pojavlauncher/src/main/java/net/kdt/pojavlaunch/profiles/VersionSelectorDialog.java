package net.kdt.pojavlaunch.profiles;

import static net.kdt.pojavlaunch.extra.ExtraCore.getValue;
import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import net.kdt.pojavlaunch.JMinecraftVersionList;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.tasks.AsyncVersionList;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class VersionSelectorDialog {
    public static void open(Context context, boolean hideCustomVersions, VersionSelectorListener listener) {
        int width = Math.min(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.92f), dp(context, 760));
        int height = Math.min(Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.90f), dp(context, 520));
        int padding = dp(context, 14);
        int contentWidth = width - padding * 2;
        int gap = dp(context, 8);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(padding, gap, padding, padding);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = LauncherUi.label(context, context.getString(R.string.version_select_hint), 18, Color.WHITE);
        LauncherUi.title(title);
        title.setMaxLines(2);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ImageButton close = new ImageButton(context);
        close.setContentDescription(context.getString(R.string.mod_detail_close));
        close.setImageDrawable(LauncherUi.icon(context, R.drawable.ic_close_white, 20, LauncherUi.MUTED));
        close.setBackground(LauncherUi.shape(context, 0, 0, 6));
        LauncherMotion.press(close);
        header.addView(close, dp(context, 40), dp(context, 40));
        root.addView(header);

        EditText search = new EditText(context);
        search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(LauncherUi.MUTED);
        search.setTextSize(13);
        search.setBackgroundResource(R.drawable.bui_field);
        search.setCompoundDrawablesRelative(LauncherUi.icon(context, R.drawable.bui_search, 17, LauncherUi.MUTED),
                null, null, null);
        search.setCompoundDrawablePadding(gap);
        search.setPaddingRelative(dp(context, 10), 0, gap, 0);

        LinearLayout filters = new LinearLayout(context);
        CheckBox releaseFilter = createFilter(context, R.string.mcl_setting_veroption_release, true);
        CheckBox snapshotFilter = createFilter(context, R.string.mcl_setting_veroption_snapshot, true);
        CheckBox betaFilter = createFilter(context, R.string.mcl_setting_veroption_oldbeta, false);
        CheckBox alphaFilter = createFilter(context, R.string.mcl_setting_veroption_oldalpha, false);
        filters.addView(releaseFilter);
        filters.addView(snapshotFilter);
        filters.addView(betaFilter);
        filters.addView(alphaFilter);

        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.setHorizontalScrollBarEnabled(false);
        filterScroll.addView(filters);
        // Measure the localized labels before deciding whether the search field fits alongside them.
        filters.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int searchWidth = contentWidth - gap - filters.getMeasuredWidth();
        boolean stacked = searchWidth < dp(context, 170);
        search.setHint((stacked ? contentWidth : searchWidth) < dp(context, 290)
                ? R.string.bui_search : R.string.download_version_search_hint);
        LinearLayout toolbar = new LinearLayout(context);
        toolbar.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        toolbar.setPadding(0, dp(context, 4), 0, gap);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(
                stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0, dp(context, 40), stacked ? 0 : 1);
        if (stacked) searchParams.bottomMargin = gap;
        else searchParams.setMarginEnd(gap);
        toolbar.addView(search, searchParams);
        toolbar.addView(filterScroll, ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 40));
        root.addView(toolbar);

        GridView listView = new GridView(context);
        listView.setNumColumns(contentWidth < dp(context, 440) ? 1 : 2);
        listView.setHorizontalSpacing(gap);
        listView.setVerticalSpacing(dp(context, 6));
        listView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        listView.setDrawSelectorOnTop(true);
        listView.setSelector(LauncherUi.shape(context, 0x1492efd2, LauncherUi.MINT, 6));
        listView.setCacheColorHint(Color.TRANSPARENT);
        root.addView(listView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        listView.setFastScrollEnabled(true);
        listView.setTextFilterEnabled(true);

        TextView empty = LauncherUi.label(context, context.getString(R.string.download_version_empty_search),
                14, LauncherUi.MUTED);
        empty.setMaxLines(3);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        listView.setEmptyView(empty);
        VersionOptionAdapter adapter = new VersionOptionAdapter(context, buildOptions(context, hideCustomVersions));
        listView.setAdapter(adapter);
        adapter.setEnabledTypes(releaseFilter.isChecked(), snapshotFilter.isChecked(),
                betaFilter.isChecked(), alphaFilter.isChecked());
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s == null ? "" : s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH && actionId != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            Tools.hideKeyboard(v);
            return true;
        });
        View.OnClickListener filterListener = v -> adapter.setEnabledTypes(
                releaseFilter.isChecked(),
                snapshotFilter.isChecked(),
                betaFilter.isChecked(),
                alphaFilter.isChecked()
        );
        releaseFilter.setOnClickListener(filterListener);
        snapshotFilter.setOnClickListener(filterListener);
        betaFilter.setOnClickListener(filterListener);
        alphaFilter.setOnClickListener(filterListener);

        AlertDialog dialog = new AlertDialog.Builder(context, R.style.BattlyDialog).setView(root).show();
        close.setOnClickListener(v -> dialog.cancel());
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(LauncherUi.shape(context, 0xff101a21, 0xff34434b, 8));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
            window.setLayout(width, height);
        }
        listView.setOnItemClickListener((parent, view, position, id) -> {
            // Use the displayed version even if the async refresh has reordered the adapter.
            if (position < 0 || position >= adapter.getCount()) return;
            VersionOption option = view instanceof VersionRow ? ((VersionRow) view).option : adapter.getItem(position);
            listener.onVersionSelected(option.id, option.snapshot);
            dialog.dismiss();
        });
        if (getValue(ExtraConstants.RELEASE_TABLE) == null) {
            boolean hasInstalledVersions = adapter.getCount() > 0;
            empty.setText(R.string.global_wait);
            new AsyncVersionList().getVersionList(versions -> {
                if (versions != null) ExtraCore.setValue(ExtraConstants.RELEASE_TABLE, versions);
                Tools.runOnUiThread(() -> {
                    if (dialog.isShowing()) {
                        empty.setText(versions == null && !hasInstalledVersions
                                ? R.string.error_no_version : R.string.download_version_empty_search);
                        if (versions != null) adapter.replaceOptions(buildOptions(context, hideCustomVersions));
                    }
                });
            }, false);
        }
    }

    private static List<VersionOption> buildOptions(Context context, boolean hideCustomVersions) {
        ArrayList<VersionOption> options = new ArrayList<>();
        if (!hideCustomVersions) {
            String[] installed = new File(Tools.DIR_GAME_NEW + "/versions").list();
            if (installed != null) {
                Arrays.sort(installed, Comparator.reverseOrder());
                for (String id : installed) {
                    options.add(new VersionOption(id, id, context.getString(R.string.mcl_setting_veroption_installed), null, null, false));
                }
            }
        }

        JMinecraftVersionList jMinecraftVersionList = (JMinecraftVersionList) getValue(ExtraConstants.RELEASE_TABLE);
        JMinecraftVersionList.Version[] versionArray = jMinecraftVersionList == null || jMinecraftVersionList.versions == null
                ? new JMinecraftVersionList.Version[0]
                : jMinecraftVersionList.versions;
        ArrayList<JMinecraftVersionList.Version> sorted = new ArrayList<>(Arrays.asList(versionArray));
        sorted.sort((left, right) -> safe(right.releaseTime).compareTo(safe(left.releaseTime)));

        for (JMinecraftVersionList.Version version : sorted) {
            String group = getGroup(context, version.type);
            boolean snapshot = "snapshot".equals(version.type);
            String displayId = "1.0.0".equals(version.id) ? "1.0.0 (1.0)" : version.id;
            options.add(new VersionOption(version.id, displayId, group, version.type, formatDate(version.releaseTime), snapshot));
        }
        return options;
    }

    private static String getGroup(Context context, String type) {
        if ("snapshot".equals(type)) return context.getString(R.string.mcl_setting_veroption_snapshot);
        if ("old_beta".equals(type)) return context.getString(R.string.mcl_setting_veroption_oldbeta);
        if ("old_alpha".equals(type)) return context.getString(R.string.mcl_setting_veroption_oldalpha);
        return context.getString(R.string.mcl_setting_veroption_release);
    }

    private static String formatDate(String value) {
        if (!Tools.isValidString(value)) return null;
        int index = value.indexOf('T');
        return index > 0 ? value.substring(0, index) : value;
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }

    private static CheckBox createFilter(Context context, int textRes, boolean checked) {
        CheckBox checkBox = new CheckBox(context);
        checkBox.setText(textRes);
        checkBox.setChecked(checked);
        checkBox.setSingleLine();
        checkBox.setTextSize(12);
        ColorStateList colors = new ColorStateList(
                new int[][] {new int[] {android.R.attr.state_checked}, new int[0]},
                new int[] {LauncherUi.MINT, LauncherUi.MUTED});
        checkBox.setButtonTintList(colors);
        checkBox.setTextColor(colors);
        checkBox.setBackground(LauncherUi.shape(context, 0xff19252c, 0, 6));
        checkBox.setPaddingRelative(0, 0, dp(context, 8), 0);
        LauncherMotion.press(checkBox);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(context, 40));
        if (textRes != R.string.mcl_setting_veroption_release) params.setMarginStart(dp(context, 4));
        checkBox.setLayoutParams(params);
        return checkBox;
    }

    private static class VersionOption {
        final String id;
        final String displayId;
        final String group;
        final String type;
        final String date;
        final boolean snapshot;

        VersionOption(String id, String displayId, String group, String type, String date, boolean snapshot) {
            this.id = id;
            this.displayId = displayId;
            this.group = group;
            this.type = type;
            this.date = date;
            this.snapshot = snapshot;
        }
    }

    private static class VersionOptionAdapter extends BaseAdapter {
        private final Context context;
        private final List<VersionOption> allOptions;
        private final ArrayList<VersionOption> visibleOptions = new ArrayList<>();
        private String currentQuery = "";
        private boolean showRelease = true;
        private boolean showSnapshot = true;
        private boolean showBeta = false;
        private boolean showAlpha = false;

        VersionOptionAdapter(Context context, List<VersionOption> allOptions) {
            this.context = context;
            this.allOptions = new ArrayList<>(allOptions);
            applyFilters();
        }

        void replaceOptions(List<VersionOption> options) {
            allOptions.clear();
            allOptions.addAll(options);
            applyFilters();
        }

        void filter(String query) {
            currentQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            applyFilters();
        }

        void setEnabledTypes(boolean release, boolean snapshot, boolean beta, boolean alpha) {
            showRelease = release;
            showSnapshot = snapshot;
            showBeta = beta;
            showAlpha = alpha;
            applyFilters();
        }

        private void applyFilters() {
            visibleOptions.clear();
            for (VersionOption option : allOptions) {
                if (!matchesType(option)) {
                    continue;
                }
                if (currentQuery.isEmpty()
                        || option.id.toLowerCase(Locale.ROOT).contains(currentQuery)
                        || option.displayId.toLowerCase(Locale.ROOT).contains(currentQuery)
                        || option.group.toLowerCase(Locale.ROOT).contains(currentQuery)
                        || (option.date != null && option.date.contains(currentQuery))) {
                    visibleOptions.add(option);
                }
            }
            notifyDataSetChanged();
        }

        private boolean matchesType(VersionOption option) {
            if (option.type == null) {
                return true;
            }
            switch (option.type) {
                case "snapshot":
                    return showSnapshot;
                case "old_beta":
                    return showBeta;
                case "old_alpha":
                    return showAlpha;
                case "release":
                default:
                    return showRelease;
            }
        }

        @Override public int getCount() {
            return visibleOptions.size();
        }

        @Override public VersionOption getItem(int position) {
            return visibleOptions.get(position);
        }

        @Override public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            VersionRow row = convertView instanceof VersionRow ? (VersionRow) convertView : new VersionRow(context);
            row.bind(getItem(position));
            return row;
        }
    }

    private static final class VersionRow extends LinearLayout {
        private final ImageView icon;
        private final TextView name;
        private final TextView meta;
        private VersionOption option;

        VersionRow(Context context) {
            super(context);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(context, 54));
            setPaddingRelative(dp(context, 12), dp(context, 6), dp(context, 10), dp(context, 6));
            setBackground(LauncherUi.shape(context, 0xff19252c, 0, 6));
            icon = new ImageView(context);
            addView(icon, dp(context, 20), dp(context, 20));

            LinearLayout labels = new LinearLayout(context);
            labels.setOrientation(VERTICAL);
            labels.setPaddingRelative(dp(context, 10), 0, dp(context, 6), 0);
            name = LauncherUi.label(context, "", 14, Color.WHITE);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            meta = LauncherUi.label(context, "", 11, LauncherUi.MUTED);
            labels.addView(name);
            labels.addView(meta);
            addView(labels, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));

            ImageView arrow = new ImageView(context);
            arrow.setImageResource(R.drawable.bui_chevron_right);
            arrow.setColorFilter(LauncherUi.MUTED);
            addView(arrow, dp(context, 16), dp(context, 16));
        }

        void bind(VersionOption option) {
            this.option = option;
            int symbol = R.drawable.bui_box;
            if (option.type == null) symbol = R.drawable.bui_hard_drive;
            else if (option.snapshot) symbol = R.drawable.bui_flask_conical;
            else if (option.type.startsWith("old_")) symbol = R.drawable.bui_history;
            icon.setImageResource(symbol);
            icon.setColorFilter(option.type == null || "release".equals(option.type)
                    ? LauncherUi.MINT : LauncherUi.MUTED);
            name.setText(option.displayId);
            meta.setText(option.date == null ? option.group : option.group + " · " + option.date);
        }
    }
}
