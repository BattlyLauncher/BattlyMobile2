package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.ipaulpro.afilechooser.FileListAdapter;
import com.kdt.pickafile.FileListView;
import com.kdt.pickafile.FileSelectedListener;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.File;

public class FileSelectorFragment extends Fragment {
    public static final String TAG = "FileSelectorFragment";
    public static final String BUNDLE_SELECT_FOLDER = "select_folder";
    public static final String BUNDLE_SELECT_FILE = "select_file";
    public static final String BUNDLE_SHOW_FILE = "show_file";
    public static final String BUNDLE_SHOW_FOLDER = "show_folder";
    public static final String BUNDLE_ROOT_PATH = "root_path";

    private Button mSelectFolderButton, mCreateFolderButton;
    private FileListView mFileListView;
    private TextView mFilePathView;

    private boolean mSelectFolder = true;
    private boolean mShowFiles = true;
    private boolean mShowFolders = true;
    private String mRootPath = Tools.DIR_GAME_NEW;


    public FileSelectorFragment(){
        super(R.layout.fragment_file_selector);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        bindViews(view);
        parseBundle();
        TextView title = view.findViewById(R.id.file_selector_title);
        title.setText(mSelectFolder ? R.string.profile_custom_path : R.string.default_control);
        mSelectFolderButton.setVisibility(mSelectFolder ? View.VISIBLE : View.GONE);
        bindFileList(view);

        mFileListView.setShowFiles(mShowFiles);
        mFileListView.setShowFolders(mShowFolders);
        File startPath = new File(mRootPath);
        mFileListView.setLockPath(startPath);
        mFileListView.listFileAt(startPath.exists() ? startPath : new File(Tools.DIR_GAME_NEW));

        mCreateFolderButton.setOnClickListener(v -> showCreateFolderDialog());

        mSelectFolderButton.setOnClickListener(v -> {
            ExtraCore.setValue(ExtraConstants.FILE_SELECTOR, removeLockPath(mFileListView.getFullPath().getAbsolutePath()));
            Tools.removeCurrentFragment(requireActivity());
        });

        mFileListView.setFileSelectedListener(new FileSelectedListener() {
            @Override
            public void onFileSelected(File file, String path) {
                ExtraCore.setValue(ExtraConstants.FILE_SELECTOR, removeLockPath(path));
                Tools.removeCurrentFragment(requireActivity());
            }
        });
    }

    private void bindFileList(View view) {
        View child = mFileListView.getChildAt(0);
        ListView list = child instanceof ListView ? (ListView) child : null;
        if (list != null) {
            list.setDivider(new ColorDrawable(0x1affffff));
            list.setDividerHeight(LauncherUi.dp(list.getContext(), 1));
            list.setSelector(LauncherUi.shape(list.getContext(), 0xff203d3a, 0, 6));
            list.setEmptyView(view.findViewById(R.id.file_selector_empty));
        }

        String rootLabel = Tools.DIR_GAME_HOME.equals(mRootPath)
                ? getString(R.string.battly_files_root) : new File(mRootPath).getName();
        // FileListView installs a fresh, filtered adapter before each path callback.
        // Keep its File objects and item listeners, changing only the row presentation.
        mFileListView.setDialogTitleListener(path -> {
            mFilePathView.setText(path.equals(mRootPath) ? rootLabel : removeLockPath(path));
            if (list == null || !(list.getAdapter() instanceof FileListAdapter)) return;
            FileListAdapter source = (FileListAdapter) list.getAdapter();
            SelectorAdapter rows = new SelectorAdapter(list.getContext());
            rows.setListItems(source.getListItems());
            list.setAdapter(rows);
        });
    }

    private static final class SelectorAdapter extends FileListAdapter {
        SelectorAdapter(Context context) {
            super(context);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Context context = parent.getContext();
            TextView row = (TextView) convertView;
            if (row == null) {
                row = LauncherUi.label(context, "", 13, 0xffffffff);
                row.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                row.setMinHeight(LauncherUi.dp(context, 42));
                int inset = LauncherUi.dp(context, 10);
                row.setPaddingRelative(inset, 0, inset, 0);
                row.setCompoundDrawablePadding(inset);
                LauncherMotion.press(row);
            }
            File file = getItem(position);
            boolean up = "..".equals(file.getName());
            boolean folder = file.isDirectory();
            row.setText(up ? context.getString(R.string.battly_files_up) : file.getName());
            row.setTextColor(up ? LauncherUi.MINT : 0xffffffff);
            int icon = up ? R.drawable.ic_arrow_back_compact
                    : folder ? R.drawable.bui_folder_open : R.drawable.ic_file;
            row.setCompoundDrawablesRelative(
                    LauncherUi.icon(context, icon, 18, folder ? LauncherUi.MINT : LauncherUi.MUTED), null,
                    folder && !up ? LauncherUi.icon(context, R.drawable.bui_chevron_right, 16, LauncherUi.MUTED) : null,
                    null);
            return row;
        }
    }

    private void showCreateFolderDialog() {
        Context context = requireContext();
        EditText editText = new EditText(context);
        editText.setSingleLine();
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(context)
                .setTitle(R.string.folder_dialog_insert_name)
                .setView(LauncherUi.dialogField(editText))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.folder_dialog_create, (dialog, which) -> {
                    File folder = new File(mFileListView.getFullPath(), editText.getText().toString());
                    if (folder.mkdir()) {
                        mFileListView.listFileAt(folder);
                    } else {
                        mFileListView.refreshPath();
                    }
                }));
    }

    private String removeLockPath(String path){
        return path.replace(mRootPath, ".");
    }

    private void parseBundle(){
        Bundle bundle = getArguments();
        if(bundle == null) return;
        mSelectFolder = bundle.getBoolean(BUNDLE_SELECT_FOLDER, mSelectFolder);
        mShowFiles = bundle.getBoolean(BUNDLE_SHOW_FILE, mShowFiles);
        mShowFolders = bundle.getBoolean(BUNDLE_SHOW_FOLDER, mShowFolders);
        mRootPath = bundle.getString(BUNDLE_ROOT_PATH, mRootPath);
    }

    private void bindViews(@NonNull View view){
        mSelectFolderButton = view.findViewById(R.id.file_selector_select_folder);
        mCreateFolderButton = view.findViewById(R.id.file_selector_create_folder);
        mFileListView = view.findViewById(R.id.file_selector);
        mFilePathView = view.findViewById(R.id.file_selector_current_path);
    }
}
