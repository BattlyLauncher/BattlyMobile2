package net.kdt.pojavlaunch.fragments;

import android.app.Activity;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.gms.ads.nativead.NativeAd;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.BattlyNativeAdHelper;
import net.kdt.pojavlaunch.utils.LauncherUi;

import androidx.appcompat.widget.TooltipCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class ControlMarketplaceAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int VIEW_TYPE_CONTROL = 0;
    private static final int VIEW_TYPE_AD = 1;

    public interface OnApplyListener {
        void onApply(JSONObject item);

        void onPreview(JSONObject item);

        void onLike(JSONObject item);

        void onSave(JSONObject item);

        boolean isLiked(JSONObject item);

        boolean isSaved(JSONObject item);
    }

    private final List<JSONObject> mItems = new ArrayList<>();
    private final List<NativeAd> mNativeAds = new ArrayList<>();
    private List<Integer> mAdPositions = java.util.Collections.emptyList();
    private final OnApplyListener mListener;
    private int mAdGeneration;
    private long mAdSeed;

    private final int columns;

    public ControlMarketplaceAdapter(int columns, OnApplyListener listener) {
        this.columns = columns;
        mListener = listener;
    }

    public void setItems(JSONArray items) {
        clearNativeAds();
        mItems.clear();
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject obj = items.optJSONObject(i);
                if (obj != null) mItems.add(obj);
            }
        }
        mAdSeed = mItems.toString().hashCode();
        rebuildAdPositions();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == VIEW_TYPE_AD) {
            FrameLayout container = new FrameLayout(parent.getContext());
            container.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new AdViewHolder(container);
        }
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_control_marketplace, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (getItemViewType(position) == VIEW_TYPE_AD) {
            ((AdViewHolder) holder).bind(mNativeAds.get(mAdPositions.indexOf(position)));
            return;
        }
        JSONObject item = mItems.get(toContentPosition(position));
        ((ViewHolder) holder).bind(item, mListener, toContentPosition(position));
    }

    @Override
    public int getItemCount() {
        return mItems.size() + mAdPositions.size();
    }

    @Override
    public int getItemViewType(int position) {
        return mAdPositions.contains(position) ? VIEW_TYPE_AD : VIEW_TYPE_CONTROL;
    }

    public boolean isFullSpanPosition(int position) {
        return getItemViewType(position) == VIEW_TYPE_AD;
    }

    public void loadNativeAds(Activity activity, String unitId) {
        clearNativeAds();
        int generation = mAdGeneration;
        for (int i = 0; i < 2; i++) {
            BattlyNativeAdHelper.load(activity, unitId, new BattlyNativeAdHelper.Callback() {
                @Override
                public void onLoaded(NativeAd ad) {
                    if (generation != mAdGeneration) {
                        ad.destroy();
                        return;
                    }
                    mNativeAds.add(ad);
                    rebuildAdPositions();
                    notifyDataSetChanged();
                }

                @Override
                public void onFailed() {
                }
            });
        }
    }

    public void clearNativeAds() {
        mAdGeneration++;
        for (NativeAd ad : mNativeAds) ad.destroy();
        mNativeAds.clear();
        mAdPositions = java.util.Collections.emptyList();
    }

    private void rebuildAdPositions() {
        mAdPositions = BattlyNativeAdHelper.randomAdPositions(
                mItems.size(), mNativeAds.size(), mAdSeed, columns);
    }

    private int toContentPosition(int adapterPosition) {
        int offset = 0;
        for (int position : mAdPositions) if (position < adapterPosition) offset++;
        return adapterPosition - offset;
    }

    static class AdViewHolder extends RecyclerView.ViewHolder {
        private final FrameLayout mContainer;

        AdViewHolder(FrameLayout container) {
            super(container);
            mContainer = container;
        }

        void bind(NativeAd ad) {
            mContainer.removeAllViews();
            mContainer.addView(BattlyNativeAdHelper.createCompactView(
                    mContainer.getContext(), ad));
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private static final int[] SCENES = {
                R.drawable.battly_valley, R.drawable.bg_battly_custom_04, R.drawable.bg_battly_custom_02,
                R.drawable.bg_battly_custom_05, R.drawable.bg_battly_custom_06, R.drawable.bg_battly_custom_03,
                R.drawable.bg_battly_custom_08, R.drawable.bg_battly_custom_01
        };
        private final TextView name, author, description, tags, downloads, like;
        private final ImageButton save;
        private final ImageView cover;
        private final View preview, apply;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            Context context = itemView.getContext();
            cover = itemView.findViewById(R.id.ctrl_item_cover);
            name = itemView.findViewById(R.id.ctrl_item_name);
            author = itemView.findViewById(R.id.ctrl_item_author);
            description = itemView.findViewById(R.id.ctrl_item_desc);
            tags = itemView.findViewById(R.id.ctrl_item_tags);
            downloads = itemView.findViewById(R.id.ctrl_item_stats);
            apply = itemView.findViewById(R.id.ctrl_item_apply_btn);
            preview = itemView.findViewById(R.id.ctrl_item_preview_btn);
            like = itemView.findViewById(R.id.ctrl_item_like_btn);
            save = itemView.findViewById(R.id.ctrl_item_save_btn);
            downloads.setBackground(LauncherUi.shape(context, 0xd509141a, 0, 6));
            downloads.setCompoundDrawablesRelative(
                    LauncherUi.icon(context, R.drawable.bui_download, 14, LauncherUi.MINT), null, null, null);
        }

        void bind(JSONObject item, OnApplyListener listener, int position) {
            Context c = itemView.getContext();
            Glide.with(cover).load(SCENES[position % SCENES.length]).centerCrop().dontAnimate().into(cover);
            name.setText(item.optString("name", c.getString(R.string.ctrl_item_unnamed)));
            author.setText(c.getString(R.string.ctrl_item_by_author,
                    item.optString("ownerName", c.getString(R.string.ctrl_item_anonymous))));
            String desc = item.optString("description", "").trim();
            description.setText(desc.isEmpty() ? c.getString(R.string.ctrl_item_no_description) : desc);
            TooltipCompat.setTooltipText(description, desc);
            TooltipCompat.setTooltipText(name, name.getText());

            JSONArray values = item.optJSONArray("tags");
            StringBuilder labels = new StringBuilder();
            for (int i = 0; values != null && i < values.length(); i++) {
                String value = values.optString(i).trim();
                if (value.isEmpty()) continue;
                if (labels.length() > 0) labels.append("  ");
                if (!value.startsWith("#")) labels.append('#');
                labels.append(value);
            }
            tags.setText(labels);
            tags.setVisibility(labels.length() == 0 ? View.GONE : View.VISIBLE);
            TooltipCompat.setTooltipText(tags, labels);
            java.text.NumberFormat numbers = java.text.NumberFormat.getIntegerInstance();
            downloads.setText(numbers.format(item.optInt("downloads")));
            downloads.setContentDescription(c.getString(R.string.bui_downloads) + ": " + downloads.getText());
            like.setText(numbers.format(item.optInt("likes")));
            boolean liked = listener.isLiked(item);
            boolean saved = listener.isSaved(item);
            like.setCompoundDrawablesRelative(LauncherUi.icon(c, R.drawable.bui_heart, 17,
                    liked ? 0xffff92ac : 0xffffffff), null, null, null);
            save.setColorFilter(saved ? 0xffffdf71 : 0xffffffff);
            flag(like, liked, 0xff572236, R.string.ctrl_liked_btn, R.string.ctrl_like_btn);
            flag(save, saved, 0xff503e16, R.string.ctrl_saved_btn, R.string.ctrl_save_btn);
            preview.setOnClickListener(v -> listener.onPreview(item));
            apply.setOnClickListener(v -> listener.onApply(item));
            like.setOnClickListener(v -> listener.onLike(item));
            save.setOnClickListener(v -> listener.onSave(item));
        }

        private void flag(View button, boolean selected, int color, int active, int idle) {
            String label = button.getContext().getString(selected ? active : idle);
            button.setSelected(selected);
            button.setBackground(LauncherUi.shape(button.getContext(), selected ? color : 0xc509141a, 0, 7));
            button.setContentDescription(label);
            TooltipCompat.setTooltipText(button, label);
        }
    }
}
