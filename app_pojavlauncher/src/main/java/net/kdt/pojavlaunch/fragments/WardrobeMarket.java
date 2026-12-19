package net.kdt.pojavlaunch.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.BattlyOfflineMode;
import net.kdt.pojavlaunch.utils.BattlySkinPreviewRenderer;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.SkinMarketplace;
import net.kdt.pojavlaunch.utils.SkinMarketplace.Skin;

import java.security.MessageDigest;
import java.util.Collections;
import java.util.List;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

final class WardrobeMarket {
    private static final int[] MODELS = {R.string.skin_market_models, R.string.battly_skins_model_classic,
            R.string.battly_skins_model_slim};
    private static final int[] SORT = {R.string.ctrl_sort_newest, R.string.ctrl_sort_popular, R.string.skin_market_rated};
    private final BattlySkinManagerFragment owner;
    private final View panel, modelButton, previous, next, retry;
    private final TextView message, counter;
    private final Button sortButton, apply;
    private final EditText search;
    private final RecyclerView list;
    private final Tiles tiles = new Tiles();
    private final Runnable searchChanged = () -> load(1);
    private int page = 1, pages = 1, sort, model, request;
    private boolean busy;
    private Skin selected;

    WardrobeMarket(BattlySkinManagerFragment owner, View root) {
        this.owner = owner;
        panel = root.findViewById(R.id.skin_market_panel);
        search = root.findViewById(R.id.skin_market_query);
        modelButton = root.findViewById(R.id.skin_market_model);
        sortButton = root.findViewById(R.id.skin_market_sort);
        message = root.findViewById(R.id.skin_market_message);
        retry = root.findViewById(R.id.skin_market_retry);
        previous = root.findViewById(R.id.skin_market_prev);
        next = root.findViewById(R.id.skin_market_next);
        counter = root.findViewById(R.id.skin_market_page);
        apply = root.findViewById(R.id.skin_market_apply);
        list = root.findViewById(R.id.skin_market_list);
        GridLayoutManager grid = new GridLayoutManager(root.getContext(), 3);
        list.setLayoutManager(grid);
        list.setAdapter(tiles);
        list.setItemAnimator(null);
        list.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int columns = Math.max(2, Math.min(7, (r - l) / dp(v.getContext(), 98)));
            if (columns != grid.getSpanCount()) grid.setSpanCount(columns);
        });
        modelButton.setOnClickListener(v -> choose(v, MODELS, model));
        sortButton.setOnClickListener(v -> choose(v, SORT, sort));
        previous.setOnClickListener(v -> load(page - 1));
        next.setOnClickListener(v -> load(page + 1));
        retry.setOnClickListener(v -> refresh());
        apply.setOnClickListener(v -> {
            if (selected != null && !busy) owner.applyCommunity(selected);
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!visible()) return;
                search.removeCallbacks(searchChanged);
                search.postDelayed(searchChanged, 380);
            }
        });
        search.setOnEditorActionListener((v, id, event) -> {
            if (id != EditorInfo.IME_ACTION_SEARCH && id != EditorInfo.IME_NULL) return false;
            Tools.hideKeyboard(search);
            load(1);
            return true;
        });
    }

    boolean visible() {
        return panel.getVisibility() == View.VISIBLE;
    }

    void open() {
        panel.setVisibility(View.VISIBLE);
        refresh();
        LauncherMotion.section(panel);
    }

    void close() {
        request++;
        search.removeCallbacks(searchChanged);
        if (search.hasFocus()) {
            Tools.hideKeyboard(search);
            search.clearFocus();
        }
        panel.setVisibility(View.GONE);
        selected = null;
        tiles.replace(Collections.emptyList());
    }

    void refresh() {
        load(page);
    }

    private void choose(View anchor, int[] labels, int active) {
        String[] options = new String[labels.length];
        for (int i = 0; i < labels.length; i++) options[i] = anchor.getResources().getString(labels[i]);
        Tools.showStyledDialog(Tools.createStyledDialogBuilder(anchor.getContext())
                .setSingleChoiceItems(options, active, (dialog, index) -> {
                    dialog.dismiss();
                    if (labels == SORT) sort = index;
                    else model = index;
                    if (visible()) load(1);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void controls(boolean loading) {
        busy = loading;
        owner.marketProgress(loading);
        counter.setText(panel.getResources().getString(R.string.mod_detail_gallery_counter, page, pages));
        sortButton.setText(SORT[sort]);
        modelButton.setContentDescription(panel.getResources().getString(MODELS[model]));
        modelButton.setBackgroundResource(model == 0 ? R.drawable.bg_battly_popup : R.drawable.bui_surface);
        enable(previous, !loading && page > 1);
        enable(next, !loading && page < pages);
        enable(apply, !loading && selected != null);
    }

    private void enable(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .45f);
    }

    private void notice(int text, boolean canRetry) {
        panel.findViewById(R.id.skin_market_notice).setVisibility(text == 0 ? View.GONE : View.VISIBLE);
        if (text != 0) message.setText(text);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    private void load(int number) {
        search.removeCallbacks(searchChanged);
        if (!visible()) return;
        int id = ++request;
        String q = search.getText().toString();
        int shape = model, order = sort;
        page = number;
        if (selected != null) owner.restorePreview();
        selected = null;
        tiles.replace(Collections.emptyList());
        if (BattlyOfflineMode.isOffline(panel.getContext())) {
            notice(R.string.skin_market_offline, false);
            controls(false);
            return;
        }
        notice(R.string.battly_skins_loading, false);
        controls(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                SkinMarketplace result = SkinMarketplace.load(q, shape, order, number);
                Tools.runOnUiThread(() -> {
                    if (id != request) return;
                    pages = result.pages;
                    if (number > pages) {
                        load(pages);
                        return;
                    }
                    tiles.replace(result.items);
                    list.scrollToPosition(0);
                    notice(result.items.isEmpty() ? R.string.skin_market_empty : 0, false);
                    controls(false);
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (id != request) return;
                    notice(R.string.skin_market_unavailable, true);
                    controls(false);
                });
            }
        });
    }

    private void tryOn(Skin skin) {
        Tools.hideKeyboard(search);
        search.clearFocus();
        int id = ++request;
        controls(true);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                String uri = "data:image/png;base64," + Base64.encodeToString(skin.texture(false), Base64.NO_WRAP);
                Tools.runOnUiThread(() -> {
                    if (id != request) return;
                    Skin old = selected;
                    selected = skin;
                    tiles.highlight(old);
                    tiles.highlight(skin);
                    owner.previewMarketSkin(uri, skin.slim);
                    controls(false);
                });
            } catch (Exception e) {
                Tools.runOnUiThread(() -> {
                    if (id != request) return;
                    Toast.makeText(panel.getContext(), R.string.skin_market_error, Toast.LENGTH_SHORT).show();
                    controls(false);
                });
            }
        });
    }

    private final class Tiles extends RecyclerView.Adapter<Tile> {
        private List<Skin> items = Collections.emptyList();

        void replace(List<Skin> skins) {
            int count = items.size();
            items = skins;
            if (count > 0) notifyItemRangeRemoved(0, count);
            if (!items.isEmpty()) notifyItemRangeInserted(0, items.size());
        }

        void highlight(Skin skin) {
            if (skin == null) return;
            int index = items.indexOf(skin);
            if (index >= 0) notifyItemChanged(index);
        }

        @NonNull @Override public Tile onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Tile(new FrameLayout(parent.getContext()));
        }

        @Override public void onBindViewHolder(@NonNull Tile tile, int position) {
            Skin skin = items.get(position);
            boolean active = skin == selected;
            tile.itemView.setSelected(active);
            tile.itemView.setBackground(LauncherUi.shape(tile.itemView.getContext(), active ? 0xff203d3a : 0xff10191f,
                    active ? LauncherUi.MINT : 0x29ffffff, 8));
            tile.label.setText(skin.name);
            tile.label.setTextColor(active ? LauncherUi.MINT : LauncherUi.MUTED);
            tile.itemView.setOnClickListener(v -> tryOn(skin));
            Glide.with(tile.picture).asBitmap().load(skin.url).override(64, 64)
                    .transform(THUMBNAIL).placeholder(R.drawable.bui_shirt).into(tile.picture);
        }

        @Override public int getItemCount() { return items.size(); }
    }

    private static class Tile extends RecyclerView.ViewHolder {
        final TextView label;
        final ImageView picture;
        Tile(FrameLayout frame) {
            super(frame);
            Context context = frame.getContext();
            int gap = dp(context, 3);
            RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(-1, dp(context, 110));
            params.setMargins(gap, gap, gap, gap);
            frame.setLayoutParams(params);
            frame.setFocusable(true);
            LauncherMotion.press(frame);
            picture = new ImageView(context);
            picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
            picture.setPadding(gap, gap * 2, gap, dp(context, 24));
            frame.addView(picture, -1, -1);
            label = LauncherUi.label(context, "", 11, LauncherUi.MUTED);
            label.setPadding(gap * 2, 0, gap * 2, gap);
            label.setGravity(Gravity.CENTER);
            frame.addView(label, new FrameLayout.LayoutParams(-1, dp(context, 24), Gravity.BOTTOM));
        }
    }

    private static final BitmapTransformation THUMBNAIL = new BitmapTransformation() {
        @NonNull @Override protected Bitmap transform(@NonNull BitmapPool pool, @NonNull Bitmap skin, int w, int h) {
            return BattlySkinPreviewRenderer.renderCardPreview(skin);
        }

        @Override public void updateDiskCacheKey(@NonNull MessageDigest digest) {
            digest.update("battly.skin.card.v1".getBytes(CHARSET));
        }
    };
}
