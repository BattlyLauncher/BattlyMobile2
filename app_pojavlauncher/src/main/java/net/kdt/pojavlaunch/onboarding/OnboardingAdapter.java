package net.kdt.pojavlaunch.onboarding;

import static net.kdt.pojavlaunch.utils.LauncherUi.dp;

import net.kdt.pojavlaunch.utils.CreatorCampaign;
import net.kdt.pojavlaunch.utils.CreatorViews;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.customcontrols.keyboard.GameKeyboardPreferences;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.BattlyBackgrounds;
import net.kdt.pojavlaunch.utils.BattlyControlLayouts;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;

import java.io.IOException;
import java.util.List;

public class OnboardingAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int SETUP = 0, CREATOR = 1, NEWS = 2;

    private final List<OnboardingSlide> mSlides;
    private final OnboardingActivity mActivity;

    public OnboardingAdapter(List<OnboardingSlide> slides, OnboardingActivity activity) {
        this.mSlides = slides;
        this.mActivity = activity;
    }

    void insertCreator(CreatorCampaign campaign) {
        int index = mSlides.size() - 1;
        mSlides.add(index, new OnboardingSlide(campaign));
        notifyItemInserted(index);
    }

    @Override public int getItemViewType(int position) {
        OnboardingSlide slide = mSlides.get(position);
        if (slide.creator != null) return CREATOR;
        return slide.artworkResId != 0 ? NEWS : SETUP;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == NEWS) {
            return new NewsViewHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_onboarding_news, parent, false));
        }
        if (viewType == CREATOR) {
            android.widget.FrameLayout page = new android.widget.FrameLayout(parent.getContext());
            page.setLayoutParams(new RecyclerView.LayoutParams(-1, -1));
            return new RecyclerView.ViewHolder(page) {};
        }
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_onboarding_slide, parent, false);
        return new SlideViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        OnboardingSlide slide = mSlides.get(position);
        if (holder instanceof NewsViewHolder) {
            ((NewsViewHolder) holder).bind(slide);
        } else if (holder instanceof SlideViewHolder) {
            ((SlideViewHolder) holder).bind(slide);
        } else {
            ViewGroup page = (ViewGroup) holder.itemView;
            page.removeAllViews();
            page.addView(new CreatorViews(mActivity, slide.creator).videos(true), -1, -1);
        }
    }

    @Override
    public int getItemCount() {
        return mSlides.size();
    }

    private static final class NewsViewHolder extends RecyclerView.ViewHolder {
        final ImageView art, icon;
        final TextView title, description;
        final View scroll;

        NewsViewHolder(View page) {
            super(page);
            art = page.findViewById(R.id.onboarding_news_art);
            icon = page.findViewById(R.id.onboarding_slide_icon);
            title = page.findViewById(R.id.onboarding_slide_title);
            description = page.findViewById(R.id.onboarding_slide_desc);
            scroll = page.findViewById(R.id.onboarding_news_scroll);
            ViewCompat.setAccessibilityHeading(title, true);
            boolean rtl = page.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            // The game uses a fixed LTR layout. Mirror only the news content, not the controls.
            if (rtl) {
                LinearLayout row = page.findViewById(R.id.onboarding_news_row);
                LinearLayout copy = page.findViewById(R.id.onboarding_news_copy);
                row.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
                copy.setGravity(Gravity.RIGHT);
                copy.setPadding(copy.getPaddingRight(), copy.getPaddingTop(),
                        copy.getPaddingLeft(), copy.getPaddingBottom());
                title.setGravity(Gravity.RIGHT);
                description.setGravity(Gravity.RIGHT);
                art.setScaleX(-1);
            }
            scroll.setBackground(new GradientDrawable(rtl ? GradientDrawable.Orientation.RIGHT_LEFT
                    : GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xf5091218, 0xd0091218, 0x08091218}));
        }

        void bind(OnboardingSlide slide) {
            scroll.scrollTo(0, 0);
            icon.setImageResource(slide.iconResId);
            title.setText(slide.titleResId);
            description.setText(slide.descResId);
            Glide.with(art).load(slide.artworkResId).centerCrop().into(art);
        }
    }

    class SlideViewHolder extends RecyclerView.ViewHolder {
        ImageView iconView;
        TextView titleView;
        TextView descView;
        View options;
        GridLayout backgroundGrid;
        GridLayout controlsGrid;
        LinearLayout gameOptions;

        public SlideViewHolder(@NonNull View itemView) {
            super(itemView);
            iconView = itemView.findViewById(R.id.onboarding_slide_icon);
            titleView = itemView.findViewById(R.id.onboarding_slide_title);
            descView = itemView.findViewById(R.id.onboarding_slide_desc);
            ViewCompat.setAccessibilityHeading(titleView, true);
            options = itemView.findViewById(R.id.onboarding_slide_options);
            backgroundGrid = itemView.findViewById(R.id.onboarding_background_grid);
            controlsGrid = itemView.findViewById(R.id.onboarding_controls_grid);
            gameOptions = itemView.findViewById(R.id.onboarding_game_options);
        }

        public void bind(OnboardingSlide slide) {
            iconView.setImageResource(slide.iconResId);
            titleView.setText(slide.titleResId);
            descView.setText(slide.descResId);
            boolean interactiveSlide = slide.isBackgroundSlide || slide.isControlsSlide || slide.isGameOptionsSlide;
            iconView.setVisibility(interactiveSlide ? View.GONE : View.VISIBLE);
            titleView.setTextSize(interactiveSlide ? 19 : 24);
            options.setVisibility(interactiveSlide ? View.VISIBLE : View.GONE);
            controlsGrid.setVisibility(slide.isControlsSlide ? View.VISIBLE : View.GONE);
            backgroundGrid.setVisibility(slide.isBackgroundSlide ? View.VISIBLE : View.GONE);
            gameOptions.setVisibility(slide.isGameOptionsSlide ? View.VISIBLE : View.GONE);

            if (slide.isGameOptionsSlide) {
                gameOptions.removeAllViews();
                if (android.os.Build.VERSION.SDK_INT >= 24) {
                    addSwitch(LauncherPreferences.REPLAY_AUTO, R.string.replay_auto, true);
                    TextView note = LauncherUi.label(itemView.getContext(), mActivity.getString(R.string.replay_auto_desc),
                            13, LauncherUi.MUTED);
                    note.setMaxLines(Integer.MAX_VALUE);
                    note.setEllipsize(null);
                    int gap = dp(note.getContext(), 12);
                    note.setPadding(gap, gap / 2, gap, gap / 2);
                    gameOptions.addView(note);
                }
                addSwitch(GameKeyboardPreferences.AUTO_OPEN, R.string.automatic_game_keyboard_title, true);
                addSwitch("disableLongPressDrop", R.string.mcl_disable_long_press_drop, false);
            } else if (slide.isBackgroundSlide) {
                BattlyBackgrounds.populateOptions(itemView.getContext(), backgroundGrid,
                        mActivity.getBackgroundPreview(), null, true);
                for (int i = 0; i < backgroundGrid.getChildCount(); i++) {
                    LauncherMotion.press(backgroundGrid.getChildAt(i));
                }
            } else if (slide.isControlsSlide) {
                populateControlOptions();
            }
        }

        private void addSwitch(String key, int title, boolean defaultValue) {
            Context context = itemView.getContext();
            SwitchCompat toggle = new SwitchCompat(context);
            toggle.setText(title);
            toggle.setTextSize(14);
            toggle.setTextColor(Color.WHITE);
            toggle.setBackgroundResource(R.drawable.bui_choice_surface);
            toggle.setChecked(LauncherPreferences.DEFAULT_PREF.getBoolean(key, defaultValue));
            int gap = dp(context, 12);
            toggle.setSwitchPadding(gap);
            toggle.setPaddingRelative(gap, gap, gap, gap);
            toggle.setMinHeight(dp(context, 54));
            toggle.setOnCheckedChangeListener((button, checked) ->
                    LauncherPreferences.DEFAULT_PREF.edit().putBoolean(key, checked).apply());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (gameOptions.getChildCount() != 0) params.topMargin = gap / 2;
            gameOptions.addView(toggle, params);
        }

        private void populateControlOptions() {
            controlsGrid.removeAllViews();
            controlsGrid.addView(createControlCard(
                    BattlyControlLayouts.CLASSIC,
                    itemView.getContext().getString(R.string.onboarding_controls_classic_title),
                    itemView.getContext().getString(R.string.onboarding_controls_classic_desc),
                    false));
            controlsGrid.addView(createControlCard(
                    BattlyControlLayouts.MODERN,
                    itemView.getContext().getString(R.string.onboarding_controls_modern_title),
                    itemView.getContext().getString(R.string.onboarding_controls_modern_desc),
                    true));
        }

        private View createControlCard(String layout, String title, String description, boolean modern) {
            Context context = itemView.getContext();
            boolean selected = BattlyControlLayouts.isSelected(layout);

            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            int inset = dp(context, 8);
            card.setPadding(inset, inset, inset, inset);
            card.setBackground(LauncherUi.shape(context, selected ? 0xff203d3a : 0xff19252c,
                    selected ? LauncherUi.MINT : 0x29ffffff, 8));
            card.setSelected(selected);
            card.setFocusable(true);
            LauncherMotion.press(card);

            GridLayout.LayoutParams gridParams = new GridLayout.LayoutParams();
            gridParams.width = 0;
            gridParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            gridParams.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            int gap = dp(context, 4);
            gridParams.setMargins(gap, gap, gap, gap);
            gridParams.setGravity(android.view.Gravity.FILL);
            card.setLayoutParams(gridParams);

            ImageView preview = new ImageView(context);
            preview.setImageResource(modern
                    ? R.drawable.preview_controls_modern
                    : R.drawable.preview_controls_classic);
            preview.setAdjustViewBounds(true);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
            preview.setMaxHeight(dp(context, 136));
            preview.setBackground(LauncherUi.shape(context, 0xff0c171d, 0, 6));
            preview.setClipToOutline(true);
            card.addView(preview, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

            TextView label = new TextView(context);
            label.setText(title);
            if (selected) label.setContentDescription(context.getString(R.string.onboarding_controls_selected, title));
            label.setTextSize(13);
            label.setTextColor(selected ? LauncherUi.MINT : Color.WHITE);
            LauncherUi.title(label);
            label.setPadding(0, inset, 0, 0);
            if (selected) {
                label.setCompoundDrawablePadding(gap);
                label.setCompoundDrawablesRelative(null, null,
                        LauncherUi.icon(context, R.drawable.bui_check, 16, LauncherUi.MINT), null);
            }
            card.addView(label);

            TextView detail = new TextView(context);
            detail.setText(description);
            detail.setTextColor(LauncherUi.MUTED);
            detail.setTextSize(12);
            detail.setPadding(0, dp(context, 2), 0, 0);
            card.addView(detail);
            ViewCompat.setScreenReaderFocusable(card, true);

            card.setOnClickListener(v -> {
                try {
                    BattlyControlLayouts.apply(context, layout);
                    Toast.makeText(context, R.string.onboarding_controls_applied, Toast.LENGTH_SHORT).show();
                    notifyDataSetChanged();
                } catch (IOException e) {
                    Toast.makeText(context, e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });

            return card;
        }

    }
}
