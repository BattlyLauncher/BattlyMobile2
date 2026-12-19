package net.kdt.pojavlaunch.fragments;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import net.kdt.pojavlaunch.CustomControlsActivity;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.customcontrols.ControlDialog;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.BattlyPlusManager;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.LauncherMotion;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class ControlMarketplaceFragment extends Fragment {
    public static final String TAG = "ControlMarketplace";

    private static final String API_BASE = "https://api.battlylauncher.com/battlylauncher/controls";
    private static final String PREFS_MARKETPLACE = "battly_control_marketplace";
    private static final String PREF_LIKED = "liked_controls";
    private static final String PREF_SAVED = "saved_controls";

    private RecyclerView mRecyclerView;
    private ControlMarketplaceAdapter mAdapter;
    private ProgressBar mProgressBar;
    private View mEmptyView;
    private EditText mSearchInput;
    private ImageButton mSearchBtn;
    private TextView mStateLabel;
    private View mRetry;
    private Button mUploadBtn;
    private TextView mPageInfo;
    private ImageButton mPrevBtn;
    private ImageButton mNextBtn;
    private TextView mSortNewest;
    private TextView mSortPopular;
    private TextView mSortLiked;

    private int mCurrentPage = 1;
    private int mTotalPages = 1;
    private String mCurrentSort = "newest";

    public ControlMarketplaceFragment() {
        super(R.layout.fragment_control_marketplace);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        mRecyclerView = view.findViewById(R.id.ctrl_recycler);
        mProgressBar = view.findViewById(R.id.ctrl_progress);
        mEmptyView = view.findViewById(R.id.ctrl_empty_text);
        mSearchInput = view.findViewById(R.id.ctrl_search_input);
        mSearchBtn = view.findViewById(R.id.ctrl_search_btn);
        mUploadBtn = view.findViewById(R.id.ctrl_upload_btn);
        mStateLabel = view.findViewById(R.id.ctrl_empty_label);
        mRetry = view.findViewById(R.id.ctrl_retry);
        mRetry.setOnClickListener(v -> loadControls());
        View clear = view.findViewById(R.id.ctrl_search_clear);
        clear.setOnClickListener(v -> {
            mSearchInput.setText("");
            mSearchBtn.performClick();
        });
        mSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        mPageInfo = view.findViewById(R.id.ctrl_page_info);
        mPrevBtn = view.findViewById(R.id.ctrl_prev_btn);
        mNextBtn = view.findViewById(R.id.ctrl_next_btn);
        mSortNewest = view.findViewById(R.id.ctrl_sort_newest);
        mSortPopular = view.findViewById(R.id.ctrl_sort_popular);
        mSortLiked = view.findViewById(R.id.ctrl_sort_liked);

        ImageButton backBtn = view.findViewById(R.id.ctrl_back_btn);
        backBtn.setOnClickListener(v -> requireActivity().getSupportFragmentManager().popBackStack());

        int width = getResources().getConfiguration().screenWidthDp;
        int columns = Math.max(1, Math.min(4, (width - 20) / 244));
        GridLayoutManager layoutManager = new GridLayoutManager(requireContext(), columns);
        mRecyclerView.setLayoutManager(layoutManager);
        mAdapter = new ControlMarketplaceAdapter(columns, new ControlMarketplaceAdapter.OnApplyListener() {
            @Override
            public void onApply(JSONObject item) {
                onApplyControl(item);
            }

            @Override
            public void onPreview(JSONObject item) {
                onPreviewControl(item);
            }

            @Override
            public void onLike(JSONObject item) {
                toggleMarketplaceFlag(PREF_LIKED, item, R.string.ctrl_liked_added, R.string.ctrl_liked_removed);
            }

            @Override
            public void onSave(JSONObject item) {
                toggleMarketplaceFlag(PREF_SAVED, item, R.string.ctrl_saved_added, R.string.ctrl_saved_removed);
            }

            @Override
            public boolean isLiked(JSONObject item) {
                return hasMarketplaceFlag(PREF_LIKED, item);
            }

            @Override
            public boolean isSaved(JSONObject item) {
                return hasMarketplaceFlag(PREF_SAVED, item);
            }
        });
        layoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return mAdapter.isFullSpanPosition(position) ? columns : 1;
            }
        });
        mRecyclerView.setAdapter(mAdapter);

        mSearchBtn.setOnClickListener(v -> {
            mCurrentPage = 1;
            loadControls();
            Tools.hideKeyboard(mSearchInput);
        });
        mSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH && actionId != EditorInfo.IME_ACTION_DONE) {
                return false;
            }
            mCurrentPage = 1;
            loadControls();
            Tools.hideKeyboard(v);
            return true;
        });

        mUploadBtn.setOnClickListener(v -> showUploadDialog());

        mPrevBtn.setOnClickListener(v -> {
            if (mCurrentPage > 1) {
                mCurrentPage--;
                loadControls();
            }
        });
        mNextBtn.setOnClickListener(v -> {
            if (mCurrentPage < mTotalPages) {
                mCurrentPage++;
                loadControls();
            }
        });

        mSortNewest.setOnClickListener(v -> sort("newest"));
        mSortPopular.setOnClickListener(v -> sort("popular"));
        mSortLiked.setOnClickListener(v -> sort("liked"));
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("marketSort", mCurrentSort);
        outState.putInt("marketPage", mCurrentPage);
        outState.putInt("marketPages", mTotalPages);
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        if (savedInstanceState != null) {
            mCurrentSort = savedInstanceState.getString("marketSort", "newest");
            mCurrentPage = savedInstanceState.getInt("marketPage", 1);
            mTotalPages = savedInstanceState.getInt("marketPages", 1);
        }
        // Wait for the search field to restore its text before requesting the page.
        updateSortChips();
        loadControls();
    }

    private void toggleMarketplaceFlag(String key, JSONObject item, int addedMessage, int removedMessage) {
        String id = item.optString("_id", "");
        if (id.isEmpty()) return;
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_MARKETPLACE, Context.MODE_PRIVATE);
        Set<String> values = new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
        boolean added;
        if (values.contains(id)) {
            values.remove(id);
            added = false;
        } else {
            values.add(id);
            added = true;
        }
        prefs.edit().putStringSet(key, values).apply();
        mAdapter.notifyDataSetChanged();
        Toast.makeText(requireContext(), added ? addedMessage : removedMessage, Toast.LENGTH_SHORT).show();
    }

    private boolean hasMarketplaceFlag(String key, JSONObject item) {
        String id = item.optString("_id", "");
        if (id.isEmpty() || getContext() == null) return false;
        SharedPreferences prefs = requireContext().getSharedPreferences(PREFS_MARKETPLACE, Context.MODE_PRIVATE);
        return prefs.getStringSet(key, new HashSet<>()).contains(id);
    }

    private void sort(String sort) {
        Tools.hideKeyboard(mSearchInput);
        mCurrentSort = sort;
        mCurrentPage = 1;
        updateSortChips();
        loadControls();
    }

    private void updateSortChips() {
        sortTab(mSortNewest, "newest", R.drawable.bui_history);
        sortTab(mSortPopular, "popular", R.drawable.bui_download);
        sortTab(mSortLiked, "liked", R.drawable.bui_heart);
    }

    private void sortTab(TextView tab, String key, int icon) {
        boolean selected = key.equals(mCurrentSort);
        int color = selected ? LauncherUi.MINT : LauncherUi.MUTED;
        tab.setSelected(selected);
        tab.setBackgroundResource(selected ? R.drawable.bui_selected : 0);
        tab.setTextColor(color);
        tab.setCompoundDrawablesRelative(getResources().getConfiguration().screenWidthDp < 730
                ? null : LauncherUi.icon(requireContext(), icon, 16, color), null, null, null);
        androidx.appcompat.widget.TooltipCompat.setTooltipText(tab, tab.getText());
        if (selected) LauncherMotion.select(tab);
    }

    private void pageButton(ImageButton button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : .35f);
    }

    private void showState(int message, boolean retry) {
        mProgressBar.setVisibility(View.GONE);
        mRecyclerView.setVisibility(View.GONE);
        mStateLabel.setText(message);
        mRetry.setVisibility(retry ? View.VISIBLE : View.GONE);
        mEmptyView.setVisibility(View.VISIBLE);
    }

    private int loadGeneration;

    private void loadControls() {
        Activity activity = getActivity();
        if (activity == null || getView() == null) return;
        int generation = ++loadGeneration;
        String q = mSearchInput.getText().toString().trim();
        int page = mCurrentPage;
        String sort = mCurrentSort;
        mProgressBar.setVisibility(View.VISIBLE);
        mRecyclerView.setVisibility(View.INVISIBLE);
        pageButton(mPrevBtn, false);
        pageButton(mNextBtn, false);
        mPageInfo.setText(getString(R.string.ctrl_page_info, page, mTotalPages));
        mEmptyView.setVisibility(View.GONE);

        new Thread(() -> {
            try {
                StringBuilder urlStr = new StringBuilder(API_BASE)
                        .append("?page=").append(page)
                        .append("&limit=20")
                        .append("&sort=").append(URLEncoder.encode(sort, "UTF-8"));
                if (!q.isEmpty()) {
                    urlStr.append("&q=").append(URLEncoder.encode(q, "UTF-8"));
                }

                URL url = new URL(urlStr.toString());
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int code = conn.getResponseCode();
                if (code == 200) {
                    String body = readStream(conn.getInputStream());
                    JSONObject resp = new JSONObject(body);
                    final JSONArray items = resp.optJSONArray("items") != null
                            ? resp.optJSONArray("items") : new JSONArray();
                    final int pages = resp.optInt("pages", 1);
                    activity.runOnUiThread(() -> {
                        if (generation != loadGeneration || !isAdded() || mAdapter == null) return;
                        mTotalPages = Math.max(1, pages);
                        mProgressBar.setVisibility(View.GONE);
                        mAdapter.setItems(items);
                        mPageInfo.setText(getString(R.string.ctrl_page_info, page, mTotalPages));
                        pageButton(mPrevBtn, page > 1);
                        pageButton(mNextBtn, page < mTotalPages);
                        if (mAdapter.getItemCount() == 0) {
                            showState(R.string.ctrl_empty, false);
                            return;
                        }
                        mRecyclerView.setVisibility(View.VISIBLE);
                        mRecyclerView.scrollToPosition(0);
                        LauncherMotion.results(mRecyclerView);
                        mAdapter.loadNativeAds(activity,
                                getString(R.string.battly_controls_native_ad_unit_id));
                    });
                } else {
                    Log.e(TAG, "loadControls HTTP " + code);
                    activity.runOnUiThread(() -> {
                        if (generation == loadGeneration && isAdded()) showState(R.string.ctrl_error_load, true);
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "loadControls exception", e);
                activity.runOnUiThread(() -> {
                    if (generation == loadGeneration && isAdded()) showState(R.string.ctrl_error_network, true);
                });
            }
        }).start();
    }

    @Override
    public void onDestroyView() {
        loadGeneration++;
        if (mAdapter != null) mAdapter.clearNativeAds();
        mRecyclerView.setAdapter(null);
        mAdapter = null;
        super.onDestroyView();
    }

    private void onApplyControl(JSONObject item) {
        String id = item.optString("_id", "");
        String name = item.optString("name", getString(R.string.customctrl_preview_fallback_name));
        if (id.isEmpty()) return;

        ControlDialog dialog = new ControlDialog(requireContext(), R.string.ctrl_apply_title, R.drawable.bui_cloud_download);
        dialog.message(getString(R.string.ctrl_apply_msg, name));
        dialog.primary(R.string.launcher_download, R.drawable.bui_download, v -> {
            dialog.dismiss();
            downloadAndApply(id, name);
        });
        dialog.show();
    }

    private void onPreviewControl(JSONObject item) {
        String id = item.optString("_id", "");
        String name = item.optString("name", getString(R.string.customctrl_preview_fallback_name));
        if (id.isEmpty()) return;

        Activity host = requireActivity();
        View root = requireView();
        mProgressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                String body = downloadControlJson(id);
                File previewDir = new File(host.getCacheDir(), "control-previews");
                if (!previewDir.exists()) previewDir.mkdirs();
                File previewFile = new File(previewDir, safeFileName(name) + ".json");
                try (FileWriter fw = new FileWriter(previewFile)) {
                    fw.write(body);
                }

                host.runOnUiThread(() -> {
                    if (getView() != root || getActivity() != host) return;
                    mProgressBar.setVisibility(View.GONE);
                    Intent intent = new Intent(requireContext(), CustomControlsActivity.class);
                    intent.putExtra(CustomControlsActivity.EXTRA_PREVIEW_CONTROL_PATH,
                            previewFile.getAbsolutePath());
                    intent.putExtra(CustomControlsActivity.EXTRA_PREVIEW_CONTROL_NAME, name);
                    startActivity(intent);
                });
            } catch (Exception e) {
                showErrorOnUi(host, root, host.getString(R.string.ctrl_error_preview));
            }
        }).start();
    }

    private void downloadAndApply(String id, String name) {
        Activity host = requireActivity();
        View root = requireView();
        mProgressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                String body = downloadControlJson(id);
                String safeName = safeFileName(name);
                File ctrlDir = new File(Tools.CTRLMAP_PATH);
                if (!ctrlDir.exists()) ctrlDir.mkdirs();
                File outFile = new File(ctrlDir, safeName + ".json");

                try (FileWriter fw = new FileWriter(outFile)) {
                    fw.write(body);
                }

                host.runOnUiThread(() -> {
                    if (getView() != root || getActivity() != host) return;
                    mProgressBar.setVisibility(View.GONE);
                    ControlDialog dialog = new ControlDialog(requireContext(),
                            R.string.ctrl_set_default_title, R.drawable.bui_check);
                    dialog.message(getString(R.string.ctrl_set_default_msg, safeName));
                    Runnable success = () -> Toast.makeText(requireContext(),
                            getString(R.string.ctrl_applied_success, safeName), Toast.LENGTH_LONG).show();
                    dialog.primary(R.string.ctrl_set_default_yes, R.drawable.bui_check, v -> {
                        dialog.dismiss();
                        String path = outFile.getAbsolutePath();
                        LauncherPreferences.PREF_DEFAULTCTRL_PATH = path;
                        LauncherPreferences.DEFAULT_PREF.edit().putString("defaultCtrl", path).apply();
                        success.run();
                    });
                    dialog.secondary(R.string.ctrl_set_default_no, success);
                    dialog.show();
                });
            } catch (Exception e) {
                showErrorOnUi(host, root, host.getString(R.string.ctrl_error_download));
            }
        }).start();
    }

    private String downloadControlJson(String id) throws Exception {
        URL url = new URL(API_BASE + "/" + id + "/download");
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(15000);

        int code = conn.getResponseCode();
        if (code != 200) {
            throw new Exception("Control download failed: HTTP " + code);
        }

        String body = readStream(conn.getInputStream());
        JSONObject controlData = new JSONObject(body);
        if (!controlData.has("mControlDataList")) {
            throw new Exception("Invalid control format");
        }
        return body;
    }

    private static String safeFileName(String name) {
        String safeName = name.replaceAll("[^a-zA-Z0-9_\\- ]", "_").trim();
        return safeName.isEmpty() ? "control" : safeName;
    }

    private void showUploadDialog() {
        Context ctx = requireContext();
        String token = BattlyPlusManager.getToken(ctx);

        if (token.isEmpty()) {
            ControlDialog dialog = new ControlDialog(ctx, R.string.ctrl_upload_auth_title, R.drawable.bui_users_round);
            dialog.message(getString(R.string.ctrl_upload_auth_msg));
            dialog.hideCancel();
            dialog.primary(android.R.string.ok, R.drawable.bui_check, v -> dialog.dismiss());
            dialog.show();
            return;
        }

        File ctrlDir = new File(Tools.CTRLMAP_PATH);
        File[] files = ctrlDir.exists() ? ctrlDir.listFiles(f -> f.getName().endsWith(".json")) : null;

        if (files == null || files.length == 0) {
            Toast.makeText(ctx, R.string.ctrl_upload_no_files, Toast.LENGTH_LONG).show();
            return;
        }

        String[] fileNames = new String[files.length];
        for (int i = 0; i < files.length; i++) {
            fileNames[i] = files[i].getName().replace(".json", "");
        }

        ControlDialog dialog = new ControlDialog(ctx, R.string.ctrl_upload_select, R.drawable.bui_folder_open);
        ListView list = new ListView(dialog.getContext());
        list.setDivider(null);
        list.setAdapter(new ArrayAdapter<>(dialog.getContext(), R.layout.item_ctrl_upload_file, fileNames));
        list.setOnItemClickListener((parent, view, position, id) -> {
            dialog.dismiss();
            showUploadDetailsDialog(files[position], token);
        });
        dialog.body(list);
        dialog.show();
    }

    private void showUploadDetailsDialog(File controlFile, String token) {
        View v = requireActivity().getLayoutInflater().inflate(R.layout.dialog_ctrl_upload, null);
        EditText nameEdit = v.findViewById(R.id.ctrl_upload_name);
        EditText descEdit = v.findViewById(R.id.ctrl_upload_desc);
        EditText tagsEdit = v.findViewById(R.id.ctrl_upload_tags);

        String defaultName = controlFile.getName().replace(".json", "");
        nameEdit.setText(defaultName);

        ControlDialog dialog = new ControlDialog(requireContext(), R.string.ctrl_upload_details, R.drawable.bui_cloud_upload);
        dialog.body(v);
        dialog.primary(R.string.ctrl_upload_publish, R.drawable.bui_cloud_upload, button -> {
            String name = nameEdit.getText().toString().trim();
            if (name.isEmpty()) {
                nameEdit.setError(getString(R.string.ctrl_upload_name_required));
                nameEdit.requestFocus();
                return;
            }
            String desc = descEdit.getText().toString().trim();
            String tagsRaw = tagsEdit.getText().toString().trim();
            dialog.dismiss();
            uploadControl(controlFile, name, desc, tagsRaw, token);
        });
        dialog.show();
    }

    private void uploadControl(File controlFile, String name, String desc, String tagsRaw, String token) {
        Activity host = requireActivity();
        View root = requireView();
        mProgressBar.setVisibility(View.VISIBLE);
        new Thread(() -> {
            try {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new java.io.FileReader(controlFile))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject controlData = new JSONObject(sb.toString());

                JSONArray tagsArray = new JSONArray();
                if (!tagsRaw.isEmpty()) {
                    String[] parts = tagsRaw.split(",");
                    for (String p : parts) {
                        String t = p.trim();
                        if (!t.isEmpty()) tagsArray.put(t);
                    }
                }

                JSONObject body = new JSONObject();
                body.put("name", name);
                body.put("description", desc);
                body.put("tags", tagsArray);
                body.put("controlData", controlData);

                byte[] bodyBytes = body.toString().getBytes(StandardCharsets.UTF_8);
                int code = 0;
                String respBody = "";
                List<String> tokens = BattlyPlusManager.getTokenCandidates(host);
                for (String candidate : tokens) {
                    URL url = new URL(API_BASE + "/upload");
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setRequestProperty("Authorization", "Bearer " + candidate);
                    conn.setDoOutput(true);
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(15000);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(bodyBytes);
                    }
                    code = conn.getResponseCode();
                    respBody = readStream(code == 200 || code == 201
                            ? conn.getInputStream() : conn.getErrorStream());
                    conn.disconnect();
                    if (code != 401 && code != 403) {
                        break;
                    }
                }

                if (code == 200 || code == 201) {
                    host.runOnUiThread(() -> {
                        if (getView() != root || getActivity() != host) return;
                        mProgressBar.setVisibility(View.GONE);
                        Toast.makeText(requireContext(),
                                R.string.ctrl_upload_pending_review,
                                Toast.LENGTH_LONG).show();
                        loadControls();
                    });
                } else {
                    JSONObject errResp = new JSONObject(respBody);
                    String errMsg = errResp.optString("error", host.getString(R.string.ctrl_error_upload));
                    showErrorOnUi(host, root, errMsg);
                }
            } catch (Exception e) {
                showErrorOnUi(host, root, host.getString(R.string.ctrl_error_upload));
            }
        }).start();
    }

    private void showErrorOnUi(Activity host, View root, String msg) {
        host.runOnUiThread(() -> {
            if (getActivity() != host || getView() != root) return;
            mProgressBar.setVisibility(View.GONE);
            mRecyclerView.setVisibility(View.VISIBLE);
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
        });
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) return "{}";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        }
    }
}
