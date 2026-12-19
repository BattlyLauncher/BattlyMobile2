package net.kdt.pojavlaunch.utils;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MINT;
import static net.kdt.pojavlaunch.utils.LauncherUi.MUTED;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.bumptech.glide.Glide;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.views.SkinPortrait;

import org.json.JSONObject;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public final class CreatorViews {
    private static final int WHITE = Color.WHITE;
    private static final int RED = 0xffc80c29;
    private final Activity activity;
    private final CreatorCampaign campaign;
    private final Locale locale;
    private final boolean compact;

    public CreatorViews(Activity activity, CreatorCampaign campaign) {
        this.activity = activity;
        this.campaign = campaign;
        locale = LocaleUtils.getCurrentLocale(activity);
        compact = activity.getResources().getConfiguration().screenWidthDp < 675;
    }

    private int dp(int size) {
        return LauncherUi.dp(activity, size);
    }

    private String copy(JSONObject panel, String key) {
        String text = CreatorCampaign.text(panel, key, locale).replace("{name}", campaign.name);
        return panel == campaign.event ? text.replace("{goal}",
                NumberFormat.getIntegerInstance(locale).format(panel.optLong("goal"))) : text;
    }

    private boolean open(String video, boolean subscribe) {
        String path = CreatorCampaign.videoId(video) ? "watch?v=" + video
                : "channel/" + campaign.channelId + (subscribe ? "?sub_confirmation=1" : "");
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/" + path)));
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(activity, R.string.creator_unavailable, Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView label(CharSequence text, int size, int color, boolean heading) {
        TextView view = LauncherUi.label(activity, text, size, color);
        view.setSingleLine(false);
        view.setMaxLines(Integer.MAX_VALUE);
        if (heading) LauncherUi.title(view);
        else view.setTypeface(Typeface.DEFAULT);
        return view;
    }

    private TextView action(String text, int icon, boolean primary) {
        TextView button = label(text, 14, primary ? WHITE : MUTED, false);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setMinHeight(dp(44));
        button.setPadding(dp(13), dp(8), dp(13), dp(8));
        if (icon != 0) button.setCompoundDrawablesRelative(
                LauncherUi.icon(activity, icon, 17, WHITE), null, null, null);
        button.setBackground(LauncherUi.shape(activity, primary ? RED : 0, 0, 8));
        LauncherMotion.press(button);
        return button;
    }

    private void art(FrameLayout host, Object source, int... shades) {
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        host.addView(image, MATCH_PARENT, MATCH_PARENT);
        Glide.with(activity).load(source).centerCrop().into(image);
        View scrim = new View(activity);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, shades));
        host.addView(scrim, MATCH_PARENT, MATCH_PARENT);
    }

    private ImageView avatar(int size) {
        ImageView photo = new ImageView(activity);
        photo.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        Glide.with(activity).load(campaign.avatar).circleCrop().placeholder(R.drawable.logo)
                .error(R.drawable.logo).into(photo);
        return photo;
    }

    private ScrollView scroll(View content) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.addView(content, MATCH_PARENT, WRAP_CONTENT);
        return scroll;
    }

    View invitation(Runnable onChannelOpen, Runnable dismiss) {
        JSONObject panel = campaign.trailer;
        FrameLayout root = new FrameLayout(activity);
        art(root, R.drawable.bg_battly_custom_04, 0xff071217, 0xef08151b, 0xc407151a, 0x110b1216, 0x110b1216);
        SkinPortrait portrait = new SkinPortrait(activity, null);
        FrameLayout.LayoutParams right = new FrameLayout.LayoutParams(
                dp(activity.getResources().getConfiguration().screenWidthDp * 43 / 100),
                MATCH_PARENT, Gravity.END);
        root.addView(portrait, right);
        HomeSkinLoader.loadCreator(activity, campaign.skin, (bitmap, slim, rig) -> {
            if (!portrait.isAttachedToWindow()) return;
            portrait.setSkin(bitmap, slim, rig);
            portrait.pose(new int[]{-32, -2, 6, 9, 9}, false);
            portrait.post(() -> portrait.react(true));
        });

        LinearLayout body = column();
        body.setGravity(Gravity.CENTER_VERTICAL);
        int inset = dp(compact ? 20 : 38);
        body.setPadding(inset, dp(18), dp(18), dp(12));
        LinearLayout identity = new LinearLayout(activity);
        identity.setGravity(Gravity.CENTER_VERTICAL);
        identity.addView(avatar(38));
        TextView handle = label(campaign.handle, 14, MINT, true);
        handle.setPadding(dp(10), 0, 0, 0);
        identity.addView(handle);
        body.addView(identity);
        TextView title = label(copy(panel, "title"), compact ? 26 : 34, WHITE, true);
        title.setPadding(0, dp(12), 0, 0);
        body.addView(title);
        TextView message = label(copy(panel, "message"), compact ? 14 : 16, 0xffedf5f6, false);
        message.setLineSpacing(dp(2), 1);
        message.setPadding(0, dp(2), 0, dp(18));
        body.addView(message);
        TextView subscribe = action(copy(panel, "action"), android.R.drawable.ic_media_play, true);
        subscribe.setOnClickListener(v -> {
            if (open("", true)) onChannelOpen.run();
        });
        body.addView(subscribe, MATCH_PARENT, WRAP_CONTENT);
        TextView later = action(copy(panel, "dismiss"), 0, false);
        later.setOnClickListener(v -> dismiss.run());
        body.addView(later, MATCH_PARENT, WRAP_CONTENT);
        root.addView(scroll(body), new FrameLayout.LayoutParams(
                dp(activity.getResources().getConfiguration().screenWidthDp * 54 / 100), MATCH_PARENT));
        return root;
    }

    public View videos(boolean onboarding) {
        JSONObject panel = onboarding ? campaign.onboarding : campaign.behind;
        LinearLayout body = column();
        int horizontal = dp(onboarding && !compact ? 36 : 14);
        body.setPadding(horizontal, dp(onboarding ? 18 : 12), horizontal, dp(14));
        body.setGravity(Gravity.CENTER_VERTICAL);
        if (!onboarding) body.setBackgroundColor(0xf0091319);

        LinearLayout profile = new LinearLayout(activity);
        FrameLayout header = new FrameLayout(activity) {
            @Override protected void onMeasure(int width, int height) {
                // Only the profile determines the height, not the banner or full-size scrim.
                profile.measure(width, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(profile.getMeasuredHeight(), MeasureSpec.EXACTLY));
            }
        };
        header.setBackground(LauncherUi.shape(activity, 0xff14212f, 0, 8));
        header.setClipToOutline(true);
        art(header, campaign.banner, 0xfd0d1a26, 0xa20e1723, 0x350e1215);
        profile.setGravity(Gravity.CENTER_VERTICAL);
        int space = dp(compact ? 10 : 16);
        profile.setPadding(space, space, space, space);
        profile.addView(avatar(compact ? 42 : 62));
        LinearLayout info = column();
        info.setPadding(space, 0, space, 0);
        info.addView(label(campaign.handle, 12, MINT, true));
        info.addView(label(copy(panel, "title"), compact ? 16 : 20, WHITE, true));
        info.addView(label(copy(panel, "message"), 13, 0xffe6f0fa, false));
        profile.addView(info, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        TextView channel = action(copy(panel, "action"), R.drawable.bui_external_link, true);
        channel.setOnClickListener(v -> open("", false));
        profile.addView(channel, dp(compact ? 100 : 130), WRAP_CONTENT);
        header.addView(profile, MATCH_PARENT, WRAP_CONTENT);
        body.addView(header, MATCH_PARENT, WRAP_CONTENT);

        List<JSONObject> videos = campaign.videos(panel);
        int columns = compact && !onboarding ? 2 : 3;
        for (int i = 0; i < videos.size(); i += columns) {
            LinearLayout row = new LinearLayout(activity);
            row.setBaselineAligned(false);
            row.setPadding(0, dp(14), 0, 0);
            for (int j = 0; j < columns; j++) {
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
                if (j != 0) cell.setMarginStart(dp(12));
                row.addView(i + j < videos.size() ? video(videos.get(i + j)) : new View(activity), cell);
            }
            body.addView(row, MATCH_PARENT, WRAP_CONTENT);
        }
        return scroll(body);
    }

    private View video(JSONObject item) {
        String id = item.optString("id");
        LinearLayout card = column();
        FrameLayout frame = new FrameLayout(activity) {
            @Override protected void onMeasure(int width, int height) {
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(
                        MeasureSpec.getSize(width) * 9 / 16, MeasureSpec.EXACTLY));
            }
        };
        frame.setBackground(LauncherUi.shape(activity, 0xff1a2631, 0, 8));
        frame.setClipToOutline(true);
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(image, MATCH_PARENT, MATCH_PARENT);
        Glide.with(activity).load("https://i.ytimg.com/vi/" + id + "/mqdefault.jpg")
                .centerCrop().error(R.drawable.battly_valley).into(image);
        ImageView play = new ImageView(activity);
        play.setImageDrawable(LauncherUi.icon(activity, android.R.drawable.ic_media_play, 14, WHITE));
        play.setPadding(dp(6), dp(4), dp(6), dp(4));
        play.setBackground(LauncherUi.shape(activity, 0xe20a0f18, 0, 5));
        FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(dp(29), dp(23), Gravity.BOTTOM | Gravity.END);
        badge.setMarginEnd(dp(6));
        badge.bottomMargin = dp(6);
        frame.addView(play, badge);
        card.addView(frame, MATCH_PARENT, WRAP_CONTENT);
        TextView category = label(copy(item, "category"), 11, MINT, true);
        category.setPadding(0, dp(6), 0, 0);
        if (category.length() != 0) card.addView(category);
        TextView title = label(copy(item, "title"), 14, WHITE, false);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        LauncherMotion.press(card);
        card.setOnClickListener(v -> open(id, false));
        return card;
    }

    View event() {
        JSONObject event = campaign.event;
        long count = event.optLong("count"), goal = event.optLong("goal");
        boolean reached = count >= goal;
        FrameLayout root = new FrameLayout(activity);
        art(root, R.drawable.battly_valley, 0xff08141b, 0xe50a141d, 0x44081319);
        LinearLayout body = column();
        int inset = dp(compact ? 16 : 26);
        body.setPadding(inset, inset, inset, inset);
        body.setGravity(Gravity.CENTER_VERTICAL);
        TextView tag = label(campaign.handle, 13, MINT, true);
        tag.setCompoundDrawablesRelative(LauncherUi.icon(activity, R.drawable.bui_users_round, 18, MINT),
                null, null, null);
        body.addView(tag);
        TextView title = label(copy(event, reached ? "reachedTitle" : "headline"), compact ? 22 : 29, WHITE, true);
        title.setPadding(0, dp(5), 0, dp(6));
        body.addView(title);
        TextView message = label(copy(event, reached ? "reachedMessage" : "message"), 14, WHITE, false);
        message.setLineSpacing(dp(2), 1f);
        body.addView(message);
        NumberFormat number = NumberFormat.getIntegerInstance(locale);
        TextView value = label(number.format(count) + " / " + number.format(goal)
                + " " + activity.getString(R.string.creator_subscribers), 15, WHITE, true);
        value.setPadding(0, dp(16), 0, dp(4));
        body.addView(value);
        LinearLayout track = new LinearLayout(activity);
        track.setBackground(LauncherUi.shape(activity, 0x44ffffff, 0, 5));
        track.setWeightSum(1f);
        View fill = new View(activity);
        fill.setBackground(LauncherUi.shape(activity, reached ? 0xffffdf69 : MINT, 0, 5));
        track.addView(fill, new LinearLayout.LayoutParams(0, MATCH_PARENT, Math.min(1f, (float) count / goal)));
        if (LauncherMotion.motionAllowed(activity)) {
            fill.setPivotX(0);
            fill.setScaleX(0);
            fill.animate().scaleX(1f).setDuration(470).start();
        }
        body.addView(track, MATCH_PARENT, dp(9));
        String date = event.optString("asOf");
        try {
            date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                    .format(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(date));
        } catch (ParseException ignored) { }
        long consulted = event.optLong("youtubeUpdatedAt");
        String timestamp = consulted > 0
                ? activity.getString(R.string.creator_youtube_update,
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                                .format(new java.util.Date(consulted)))
                : activity.getString(R.string.creator_approx, date);
        TextView updated = label(timestamp, 12, MUTED, false);
        updated.setPadding(0, dp(6), 0, dp(14));
        body.addView(updated);
        String reachedAction = copy(event, "reachedAction");
        TextView action = action(reached && !reachedAction.isEmpty() ? reachedAction : copy(event, "action"),
                R.drawable.bui_external_link, true);
        String video = event.optString(reached ? "reachedVideo" : "video", "");
        action.setOnClickListener(v -> open(video, false));
        body.addView(action, WRAP_CONTENT, WRAP_CONTENT);
        int width = activity.getResources().getConfiguration().screenWidthDp;
        root.addView(scroll(body), dp(width * (compact ? 63 : 50) / 100), MATCH_PARENT);
        return root;
    }

    public void bindNews(LinearLayout rail, FrameLayout host, View articles, Runnable deselectArticle) {
        if (campaign.behind != null) {
            tab(rail, host, articles, deselectArticle, campaign.behind, android.R.drawable.ic_media_play);
        }
        if (campaign.event != null) {
            tab(rail, host, articles, deselectArticle, campaign.event, R.drawable.bui_users_round);
        }
        rail.setVisibility(rail.getChildCount() == 0 ? View.GONE : View.VISIBLE);
    }

    private void tab(LinearLayout rail, FrameLayout host, View articles, Runnable deselectArticle,
                     JSONObject panel, int icon) {
        TextView entry = LauncherUi.rail(rail, R.string.bui_news, icon, false);
        entry.setTag(panel == campaign.event);
        entry.setText(copy(panel, "title"));
        entry.setSingleLine(false);
        entry.setMaxLines(2);
        entry.setOnClickListener(v -> {
            if (v.isSelected()) return;
            deselectArticle.run();
            for (int i = 0; i < rail.getChildCount(); i++) {
                TextView tab = (TextView) rail.getChildAt(i);
                LauncherUi.mark(tab, tab == entry);
            }
            articles.setVisibility(View.GONE);
            host.removeAllViews();
            View page = panel == campaign.event ? event() : videos(false);
            host.addView(page, MATCH_PARENT, MATCH_PARENT);
            host.setVisibility(View.VISIBLE);
            LauncherMotion.section(page);
        });
    }
}
