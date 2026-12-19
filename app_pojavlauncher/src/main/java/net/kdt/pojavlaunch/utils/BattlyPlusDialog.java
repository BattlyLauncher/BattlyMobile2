package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import net.kdt.pojavlaunch.R;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Presentation only: available plans and all actions come from the billing session. */
final class BattlyPlusDialog extends Dialog {
    private static final int PANEL = 0xff19221f, FOOT = 0xff121b17, TEXT = 0xfff6f7f4,
            SOFT = 0xffc4cfc7, MINT = 0xff9ae5cd, GOLD = 0xffffda62, LINE = 0xff52625a;
    private final int width;
    private final boolean wide;
    private final TextView title, notice;
    private final LinearLayout cards;
    final Button restore, primary;
    private final PlanCard[] choices = new PlanCard[2];
    private final String[] prices = new String[2];
    private final Runnable[] buy = new Runnable[2];
    private int selected = 1;
    private boolean managed;

    BattlyPlusDialog(Activity activity) {
        super(activity);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        int available = activity.getWindow().getDecorView().getWidth();
        if (available <= 0) available = activity.getResources().getDisplayMetrics().widthPixels;
        width = Math.min(dp(865), Math.round(available * .94f));
        wide = width >= dp(520);

        ScrollView scroll = new ScrollView(getContext());
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(shape(PANEL, 12, 0, 0));
        scroll.setForeground(shape(Color.TRANSPARENT, 12, 1, LINE));
        scroll.setClipToOutline(true);
        LinearLayout root = column();
        scroll.addView(root);
        LinearLayout sheet = new LinearLayout(getContext());
        sheet.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.addView(sheet);
        sheet.addView(cover(), wide ? new LinearLayout.LayoutParams(0, MATCH_PARENT, .45f)
                : new LinearLayout.LayoutParams(MATCH_PARENT, dp(143)));
        LinearLayout offer = column();
        boolean roomy = width >= dp(720) && activity.getResources().getConfiguration().screenHeightDp >= 340;
        pad(offer, roomy ? 24 : 15, roomy ? 12 : 5, roomy ? 24 : 15, roomy ? 20 : 12);
        sheet.addView(offer, wide ? new LinearLayout.LayoutParams(0, WRAP_CONTENT, .55f)
                : new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        LinearLayout heading = row();
        offer.addView(heading);
        title = label(R.string.battly_play_pick, 20, TEXT, true);
        heading.addView(title, weight());
        ImageButton close = new ImageButton(getContext());
        close.setImageResource(R.drawable.ic_close_white);
        close.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pad(close, 13, 13, 13, 13);
        close.setColorFilter(SOFT);
        close.setBackground(ripple(shape(Color.TRANSPARENT, 6, 0, 0)));
        close.setContentDescription(getContext().getString(R.string.mod_detail_close));
        close.setOnClickListener(v -> dismiss());
        heading.addView(close, dp(48), dp(48));
        cards = row();
        LinearLayout.LayoutParams cardRow = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        if (roomy) cardRow.setMargins(0, dp(7), 0, dp(10));
        offer.addView(cards, cardRow);
        notice = label(R.string.battly_play_loading, 14, SOFT, false);
        notice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        offer.addView(notice);
        benefit(offer, R.drawable.ic_battly_social, R.string.battly_play_invites);
        benefit(offer, R.drawable.ic_plus_clock, R.string.battly_play_rooms);
        benefit(offer, R.drawable.ic_plus_cape, R.string.battly_play_capes);

        View divider = new View(getContext());
        divider.setBackgroundColor(LINE);
        root.addView(divider, MATCH_PARENT, dp(1));
        boolean inline = width >= dp(690) && activity.getResources().getConfiguration().fontScale <= 1.15f;
        LinearLayout footer = inline ? row() : column();
        pad(footer, roomy ? 22 : 16, roomy ? 13 : 8, roomy ? 22 : 16, roomy ? 13 : 8);
        footer.setBackgroundColor(FOOT);
        root.addView(footer);
        LinearLayout fine = column();
        fine.addView(label(R.string.battly_play_crossplatform, 12, TEXT, true));
        fine.addView(label(R.string.battly_play_terms, 12, SOFT, false));
        footer.addView(fine, inline ? weight() : new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        LinearLayout actions = row();
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.addView(actions);
        restore = action(R.string.battly_play_restore, false);
        primary = action(R.string.battly_play_subscribe, true);
        primary.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_plus_next, 0);
        primary.setCompoundDrawablePadding(dp(6));
        boolean tight = width < dp(400) || activity.getResources().getConfiguration().fontScale > 1.15f;
        actions.addView(restore, tight ? weight() : wrap());
        actions.addView(primary, tight ? weight() : wrap());
        restore.setEnabled(false);
        primary.setEnabled(false);
        setContentView(scroll);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    }

    @Override public void show() {
        super.show();
        getWindow().setLayout(width, WRAP_CONTENT);
    }

    private FrameLayout cover() {
        FrameLayout hero = new FrameLayout(getContext()) {
            @Override protected void onMeasure(int w, int h) {
                // A wrap-content row should follow its text, not the wallpaper's intrinsic height.
                if (wide && MeasureSpec.getMode(h) != MeasureSpec.EXACTLY) {
                    h = MeasureSpec.makeMeasureSpec(dp(215), MeasureSpec.EXACTLY);
                }
                super.onMeasure(w, h);
            }
        };
        ImageView art = new ImageView(getContext());
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setImageResource(R.drawable.bg_battly_custom_04);
        hero.addView(art, MATCH_PARENT, MATCH_PARENT);
        View shade = new View(getContext());
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x90100d19, 0x00101712, 0xdc101712}));
        hero.addView(shade, MATCH_PARENT, MATCH_PARENT);
        LinearLayout caption = row();
        ImageView logo = new ImageView(getContext());
        logo.setImageResource(R.drawable.logo);
        caption.addView(logo, dp(27), dp(27));
        TextView worlds = label(R.string.battly_play_worlds_brand, 14, TEXT, true);
        pad(worlds, 7, 0, 0, 0);
        caption.addView(worlds);
        hero.addView(caption, inset(Gravity.TOP | Gravity.START));
        LinearLayout brand = column();
        TextView name = label(R.string.battly_plus_title, wide ? 52 : 38, TEXT, true);
        name.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        SpannableString word = new SpannableString("Battly+");
        word.setSpan(new ForegroundColorSpan(GOLD), word.length()-1, word.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        name.setText(word);
        brand.addView(name);
        brand.addView(label(R.string.battly_play_tagline, 16, TEXT, false));
        hero.addView(brand, inset(Gravity.BOTTOM | Gravity.START));
        return hero;
    }

    void message(int id) {
        notice.setText(id);
        notice.setVisibility(View.VISIBLE);
    }

    void clearOffers() {
        cards.removeAllViews();
        if (!managed) {
            primary.setEnabled(false);
            primary.setOnClickListener(null);
        }
    }

    void manage(Runnable openPlay) {
        managed = true;
        clearOffers();
        title.setText(R.string.battly_play_membership);
        message(R.string.battly_play_already_plus);
        primary.setText(R.string.battly_play_manage);
        primary.setOnClickListener(v -> openPlay.run());
        primary.setEnabled(true);
    }

    void offers(String month, String year, Runnable monthly, Runnable yearly, int current) {
        prices[0] = month;
        prices[1] = year;
        buy[0] = monthly;
        buy[1] = yearly;
        if (managed) selected = current;
        else if (selected < 0 || prices[selected] == null) selected = year == null ? 0 : 1;
        notice.setVisibility(managed && current < 0 ? View.VISIBLE : View.GONE);
        cards.removeAllViews();
        for (int i = 0; i < 2; i++) {
            if (prices[i] == null) { choices[i] = null; continue; }
            PlanCard card = new PlanCard(i);
            LinearLayout.LayoutParams lp = weight();
            if (cards.getChildCount() != 0) lp.setMarginStart(dp(8));
            cards.addView(card, lp);
            choices[i] = card;
            final int index = i;
            card.setEnabled(!managed);
            if (!managed) card.setOnClickListener(v -> { selected = index; paintCards(); });
        }
        paintCards();
    }

    private void paintCards() {
        for (int i = 0; i < 2; i++) {
            PlanCard card = choices[i];
            if (card == null) continue;
            boolean checked = i == selected;
            String name = getContext().getString(i == 0 ? R.string.battly_play_month : R.string.battly_play_year);
            String note = getContext().getString(managed && checked ? R.string.battly_play_current_plan
                    : i == 0 ? R.string.battly_play_month_note : R.string.battly_play_year_note);
            String price = getContext().getString(i == 0 ? R.string.battly_play_monthly : R.string.battly_play_yearly, prices[i]);
            SpannableString text = new SpannableString(price);
            int amount = price.indexOf(prices[i]);
            if (amount >= 0) {
                text.setSpan(new RelativeSizeSpan(1.65f), amount, amount + prices[i].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), amount, amount + prices[i].length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            card.price.setText(text);
            card.note.setText(note);
            card.note.setTextColor(checked ? 0xffbcf4df : SOFT);
            card.indicator.setText(checked ? "\u2713" : "");
            card.indicator.setBackground(shape(checked ? MINT : Color.TRANSPARENT, 10, 1, checked ? MINT : SOFT));
            card.setContentDescription(name + ", " + price + ", " + note);
            card.setSelected(checked);
            card.setBackground(ripple(shape(checked ? 0xff243c34 : 0xff222d28, 7,
                    checked ? 2 : 1, checked ? MINT : 0xff68786c)));
        }
        if (!managed && selected >= 0 && buy[selected] != null) {
            primary.setText(selected == 0 ? R.string.battly_play_continue_month : R.string.battly_play_continue_year);
            primary.setEnabled(true);
            primary.setOnClickListener(v -> buy[selected].run());
        }
    }

    private final class PlanCard extends LinearLayout {
        final TextView price, note, indicator;
        PlanCard(int index) {
            super(BattlyPlusDialog.this.getContext());
            setOrientation(VERTICAL);
            pad(this, 12, 11, 12, 11);
            setFocusable(!managed);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            LinearLayout header = row();
            header.addView(label(index == 0 ? R.string.battly_play_month : R.string.battly_play_year,
                    14, TEXT, true), weight());
            indicator = new TextView(getContext());
            indicator.setTextSize(12);
            indicator.setGravity(Gravity.CENTER);
            indicator.setIncludeFontPadding(false);
            indicator.setTextColor(0xff10291e);
            header.addView(indicator, dp(17), dp(17));
            addView(header);
            price = label(0, 13, TEXT, false);
            pad(price, 0, 5, 0, 3);
            addView(price);
            note = label(0, 12, SOFT, false);
            addView(note);
        }
        @Override public CharSequence getAccessibilityClassName() { return "android.widget.RadioButton"; }
        @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setCheckable(true);
            info.setChecked(isSelected());
        }
    }

    private void benefit(LinearLayout parent, int icon, int string) {
        LinearLayout line = row();
        pad(line, 0, 6, 0, 0);
        ImageView image = new ImageView(getContext());
        image.setImageResource(icon);
        image.setColorFilter(MINT);
        line.addView(image, dp(17), dp(17));
        TextView text = label(string, 14, TEXT, false);
        pad(text, 8, 0, 0, 0);
        line.addView(text);
        parent.addView(line);
    }

    private Button action(int string, boolean filled) {
        Button b = new Button(getContext());
        b.setAllCaps(false);
        b.setText(string);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(48));
        b.setBackgroundTintList(null);
        b.setStateListAnimator(null);
        b.setBackground(ripple(shape(filled ? MINT : Color.TRANSPARENT, 6, 0, 0)));
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled}, new int[]{}},
                new int[]{filled ? 0xff496057 : 0xff9ca8a1, filled ? 0xff11251c : TEXT}));
        pad(b, 10, 4, 10, 4);
        return b;
    }

    private FrameLayout.LayoutParams inset(int gravity) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, gravity);
        int n = dp(wide ? 20 : 12);
        lp.setMargins(n, n, n, n);
        return lp;
    }
    private LinearLayout column() {
        LinearLayout v = new LinearLayout(getContext());
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }
    private LinearLayout row() {
        LinearLayout v = new LinearLayout(getContext());
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private TextView label(int string, int size, int color, boolean bold) {
        TextView v = new TextView(getContext());
        if (string != 0) v.setText(string);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setIncludeFontPadding(false);
        return v;
    }
    private LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1); }
    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT); }
    private int dp(int v) { return Math.round(v * getContext().getResources().getDisplayMetrics().density); }
    private void pad(View v, int l, int t, int r, int b) { v.setPaddingRelative(dp(l), dp(t), dp(r), dp(b)); }
    private GradientDrawable shape(int color, int radius, int stroke, int border) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        if (stroke > 0) bg.setStroke(dp(stroke), border);
        return bg;
    }
    private RippleDrawable ripple(GradientDrawable bg) {
        return new RippleDrawable(ColorStateList.valueOf(0x337fba9f), bg, null);
    }
}
