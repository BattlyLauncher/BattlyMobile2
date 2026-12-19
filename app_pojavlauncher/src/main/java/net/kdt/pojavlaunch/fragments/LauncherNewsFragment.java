package net.kdt.pojavlaunch.fragments;


import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import android.widget.LinearLayout;
import net.kdt.pojavlaunch.utils.LauncherUi;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.utils.LocaleUtils;
import net.kdt.pojavlaunch.utils.CreatorCampaign;
import net.kdt.pojavlaunch.utils.BattlyOfflineMode;
import net.kdt.pojavlaunch.utils.CreatorViews;
import net.kdt.pojavlaunch.utils.NewsLocalePolicy;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public class LauncherNewsFragment extends Fragment {
    public static final String TAG = "LauncherNewsFragment";
    private RecyclerView mNewsPager;
    private NewsCardAdapter mNewsCardAdapter;
    private CreatorCampaign displayedCampaign;
    private final Runnable refreshCounter = () -> {
        if (isResumed() && isChallengeVisible()) loadCreator();
    };

    public LauncherNewsFragment() {
        super(R.layout.fragment_launcher_news);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        bindNewsPanel(view);
    }

    @Override public void onResume() {
        super.onResume();
        if (displayedCampaign == null || isChallengeVisible()) loadCreator();
    }

    @Override public void onPause() {
        mNewsPager.removeCallbacks(refreshCounter);
        super.onPause();
    }

    private boolean isChallengeVisible() {
        LinearLayout rail = requireView().findViewById(R.id.creator_tabs);
        for (int i = 0; i < rail.getChildCount(); i++) {
            View entry = rail.getChildAt(i);
            if (entry.isSelected() && Boolean.TRUE.equals(entry.getTag())) return true;
        }
        return false;
    }

    private void scheduleCounterRefresh() {
        mNewsPager.removeCallbacks(refreshCounter);
        if (isResumed() && displayedCampaign != null && !BattlyOfflineMode.isOffline(requireContext())) {
            mNewsPager.postDelayed(refreshCounter, CreatorCampaign.refreshDelay());
        }
    }

    private void loadCreator() {
        View view = requireView();
        CreatorCampaign.load(requireContext(), () -> {
            if (!isResumed() || view != getView()) return;
            boolean showing = isChallengeVisible();
            if (displayedCampaign != null && !showing) return;
            CreatorCampaign campaign = CreatorCampaign.active(requireContext());
            if (campaign == displayedCampaign) {
                if (showing) scheduleCounterRefresh();
                return;
            }
            displayedCampaign = campaign;
            LinearLayout index = view.findViewById(R.id.bui_news_index);
            LinearLayout rail = view.findViewById(R.id.creator_tabs);
            android.widget.FrameLayout page = view.findViewById(R.id.creator_panel);
            rail.removeAllViews();
            rail.setVisibility(View.GONE);
            if (campaign != null) {
                new CreatorViews(requireActivity(), campaign).bindNews(rail, page, mNewsPager, () -> {
                    markArticle(index, -1);
                    scheduleCounterRefresh();
                });
            }
            if (!showing) return;
            for (int i = 0; i < rail.getChildCount(); i++) {
                View tab = rail.getChildAt(i);
                if (Boolean.TRUE.equals(tab.getTag())) {
                    tab.performClick();
                    return;
                }
            }
            page.removeAllViews();
            page.setVisibility(View.GONE);
            mNewsPager.setVisibility(View.VISIBLE);
            markArticle(index, ((LinearLayoutManager) mNewsPager.getLayoutManager()).findFirstVisibleItemPosition());
        });
    }

    @Override
    public void onDestroyView() {
        displayedCampaign = null;
        mNewsPager.clearOnScrollListeners();
        mNewsPager.setAdapter(null);
        mNewsPager = null;
        mNewsCardAdapter = null;
        super.onDestroyView();
    }

    private static final String BATLLY_NEWS_URL_BASE = "https://api.battlylauncher.com/battlylauncher/launcher/news-launcher/mobile.";
    private static final Object NEWS_LOCK = new Object();
    private static List<NewsCard> sCachedNewsCards;
    private static String sCachedNewsLocale;
    private static boolean sNewsRequestInFlight;

    private void bindNewsPanel(View view) {
        mNewsPager = view.findViewById(R.id.launcher_news_pager);
        mNewsCardAdapter = new NewsCardAdapter();
        LinearLayoutManager manager = new LinearLayoutManager(requireContext());
        mNewsPager.setLayoutManager(manager);
        LinearLayout index = view.findViewById(R.id.bui_news_index);
        mNewsPager.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView list, int dx, int dy) {
                int first = manager.findFirstVisibleItemPosition();
                if (first < 0) return;
                View top = manager.findViewByPosition(first);
                int active = first;
                if (list.canScrollVertically(-1) && !list.canScrollVertically(1)) {
                    active = manager.findLastVisibleItemPosition();
                } else if (top != null && manager.getDecoratedBottom(top) <= list.getPaddingTop()) {
                    active++;
                }
                if (list.getVisibility() == View.VISIBLE) markArticle(index, active);
            }
        });
        mNewsPager.setAdapter(mNewsCardAdapter);
        loadNews();
    }

    private void loadNews() {
        String newsLocale = getNewsLocale();
        String unavailableText = getString(R.string.launcher_news_unavailable);
        String loadingText = getString(R.string.launcher_news_loading);
        boolean hasMemoryCache;
        synchronized (NEWS_LOCK) {
            hasMemoryCache = sCachedNewsCards != null && newsLocale.equals(sCachedNewsLocale);
            if (hasMemoryCache) {
                bindNewsCards(sCachedNewsCards);
            }
            if (sNewsRequestInFlight) {
                if (mNewsCardAdapter != null && mNewsCardAdapter.getItemCount() == 0) {
                    setNewsLoading(loadingText);
                }
                return;
            }
            sNewsRequestInFlight = true;
        }
        if (!hasMemoryCache) setNewsLoading(loadingText);
        PojavApplication.sExecutorService.execute(() -> {
            List<NewsCard> cards;
            try {
                cards = loadBattlyNews(newsLocale, unavailableText);
            } catch (Exception e) {
                Log.w(TAG, "Failed to load Battly news", e);
                cards = NewsCard.error(unavailableText);
            }
            synchronized (NEWS_LOCK) {
                sCachedNewsCards = cards;
                sCachedNewsLocale = newsLocale;
                sNewsRequestInFlight = false;
            }
            List<NewsCard> finalCards = cards;
            Tools.runOnUiThread(() -> {
                if (!isAdded()) {
                    return;
                }
                if (mNewsCardAdapter != null && mNewsPager != null) {
                    bindNewsCards(finalCards);
                }
            });
        });
    }

    private void setNewsLoading(String loadingText) {
        if (mNewsCardAdapter == null) {
            return;
        }
        mNewsCardAdapter.setCards(NewsCard.loading(loadingText));
        if (mNewsPager != null) {
            mNewsPager.scrollToPosition(0);
        }
    }

    private static void markArticle(LinearLayout index, int position) {
        for (int i = 0; i < index.getChildCount(); i++) {
            TextView entry = (TextView) index.getChildAt(i);
            boolean selected = Integer.valueOf(position).equals(entry.getTag());
            if (entry.isSelected() != selected) LauncherUi.mark(entry, selected);
        }
    }

    private void bindNewsCards(List<NewsCard> cards) {
        if (mNewsCardAdapter == null || mNewsPager == null) {
            return;
        }
        LinearLayout index = requireView().findViewById(R.id.bui_news_index);
        index.removeAllViews();
        int inset = LauncherUi.dp(requireContext(), 9);
        for (int i = 0; i < cards.size(); i++) {
            NewsCard card = cards.get(i);
            if (!Tools.isValidString(card.title) && !Tools.isValidString(card.dateText)) continue;
            TextView entry = LauncherUi.label(requireContext(),
                    Tools.isValidString(card.title) ? card.title : card.dateText, 13, LauncherUi.MUTED);
            entry.setMaxLines(3);
            entry.setPadding(inset, inset, inset, inset);
            entry.setMinHeight(LauncherUi.dp(requireContext(), 44));
            int position = i;
            entry.setTag(position);
            entry.setOnClickListener(v -> {
                if (mNewsPager.getVisibility() != View.VISIBLE) {
                    LinearLayout rail = requireView().findViewById(R.id.creator_tabs);
                    for (int j = 0; j < rail.getChildCount(); j++) {
                        LauncherUi.mark((TextView) rail.getChildAt(j), false);
                    }
                    android.widget.FrameLayout page = requireView().findViewById(R.id.creator_panel);
                    page.removeAllViews();
                    page.setVisibility(View.GONE);
                    mNewsPager.setVisibility(View.VISIBLE);
                }
                LinearLayoutManager layout = (LinearLayoutManager) mNewsPager.getLayoutManager();
                layout.scrollToPositionWithOffset(position, 0);
                markArticle(index, position);
            });
            LauncherUi.mark(entry, i == 0 && mNewsPager.getVisibility() == View.VISIBLE);
            index.addView(entry, -1, -2);
        }
        mNewsCardAdapter.setCards(cards);
        mNewsPager.scrollToPosition(0);
    }

    private List<NewsCard> loadBattlyNews(String newsLocale, String unavailableText) throws Exception {
        DownloadUtils.ParseCallback<List<NewsCard>> parser = input -> {
                    try {
                        JsonArray newsArray = Tools.GLOBAL_GSON.fromJson(input, JsonArray.class);
                        if (newsArray == null || newsArray.size() == 0) {
                            throw new IOException("News payload is empty");
                        }
                        ArrayList<NewsCard> cards = new ArrayList<>();
                        for (int i = 0; i < newsArray.size(); i++) {
                            JsonObject object = newsArray.get(i).getAsJsonObject();
                            cards.add(new NewsCard(
                                    getJsonString(object, "id", String.valueOf(i)),
                                    "",
                                    getJsonString(object, "title", getString(R.string.launcher_news_battly)),
                                    getJsonString(object, "content", ""),
                                    getJsonString(object, "author", getString(R.string.launcher_news_unknown_author)),
                                    formatBattlyDate(getJsonString(object, "publish_date", ""))));
                        }
                        return cards;
                    } catch (Exception e) {
                        throw new DownloadUtils.ParseException(e);
                    }
                };

        List<NewsCard> englishCards = new ArrayList<>();
        try {
            englishCards = loadRemoteNews("en", parser);
        } catch (Exception englishError) {
            Log.w(TAG, "Unable to load the server-backed English news cache", englishError);
        }

        if (NewsLocalePolicy.DEFAULT_LOCALE.equals(newsLocale)) {
            if (!englishCards.isEmpty()) return englishCards;
            return NewsCard.error(unavailableText);
        }

        List<NewsCard> localizedCards = new ArrayList<>();
        try {
            localizedCards = loadRemoteNews(newsLocale, parser);
        } catch (Exception localizedError) {
            Log.i(TAG, "Localized news unavailable for " + newsLocale + "; falling back per item to English");
        }
        List<NewsCard> mergedCards = mergeNewsCards(englishCards, localizedCards);
        return mergedCards.isEmpty() ? NewsCard.error(unavailableText) : mergedCards;
    }

    private List<NewsCard> loadRemoteNews(String newsLocale,
                                          DownloadUtils.ParseCallback<List<NewsCard>> parser)
            throws Exception {
        String cacheName = "battly_mobile_news_" + newsLocale + ".json";
        if (BattlyOfflineMode.isOffline(PojavApplication.getAppContext())) {
            return DownloadUtils.readStringCache(cacheName, parser);
        }
        return DownloadUtils.downloadStringFreshWithCacheFallback(
                BATLLY_NEWS_URL_BASE + newsLocale + ".json", cacheName, parser);
    }

    private List<NewsCard> mergeNewsCards(List<NewsCard> baseCards, List<NewsCard> translatedCards) {
        Map<String, NewsCard> cardsById = new LinkedHashMap<>();
        if (baseCards != null) {
            for (NewsCard card : baseCards) cardsById.put(card.id, card);
        }
        if (translatedCards != null) {
            for (NewsCard card : translatedCards) cardsById.put(card.id, card);
        }
        return new ArrayList<>(cardsById.values());
    }

    private String getNewsLocale() {
        return NewsLocalePolicy.resolve(LocaleUtils.getCurrentLocale(PojavApplication.getAppContext()));
    }

    private String getJsonString(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        String value = object.get(key).getAsString();
        return Tools.isValidString(value) ? value : fallback;
    }

    private String formatBattlyDate(String value) {
        return formatDate(value, "yyyy-MM-dd HH:mm:ss");
    }

    private String formatDate(String value, String sourcePattern) {
        if (!Tools.isValidString(value)) {
            return "";
        }
        try {
            Date date = new SimpleDateFormat(sourcePattern, Locale.US).parse(value);
            return new SimpleDateFormat("d / M / yyyy", Locale.US).format(date);
        } catch (Exception ignored) {
            return value;
        }
    }

    private static class NewsCard {
        final String id;
        final String source;
        final String title;
        final String content;
        final String author;
        final String dateText;

        NewsCard(String id, String source, String title, String content, String author, String dateText) {
            this.id = id;
            this.source = source;
            this.title = title;
            this.content = content;
            this.author = author;
            this.dateText = dateText;
        }

        static List<NewsCard> loading(String message) {
            ArrayList<NewsCard> cards = new ArrayList<>();
            cards.add(new NewsCard("status", "", "", message, "", ""));
            return cards;
        }

        static List<NewsCard> error(String message) {
            return loading(message);
        }
    }

    private static class NewsCardAdapter extends RecyclerView.Adapter<NewsCardAdapter.ViewHolder> {
        private final ArrayList<NewsCard> mCards = new ArrayList<>();

        void setCards(List<NewsCard> cards) {
            mCards.clear();
            if (cards != null) {
                mCards.addAll(cards);
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_launcher_news_card, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            NewsCard card = mCards.get(position);
            holder.source.setText(card.source);
            holder.source.setVisibility(Tools.isValidString(card.source) ? View.VISIBLE : View.GONE);
            holder.title.setText(card.title);
            holder.title.setVisibility(Tools.isValidString(card.title) ? View.VISIBLE : View.GONE);
            holder.date.setText(card.dateText);
            holder.date.setVisibility(Tools.isValidString(card.dateText) ? View.VISIBLE : View.GONE);
            holder.bindContent(card.content);
            holder.author.setText(card.author);
            holder.author.setVisibility(Tools.isValidString(card.author) ? View.VISIBLE : View.GONE);
        }

        @Override
        public int getItemCount() {
            return mCards.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView source;
            final TextView title;
            final TextView date;
            final WebView content;
            final TextView author;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                source = itemView.findViewById(R.id.news_card_source);
                title = itemView.findViewById(R.id.news_card_title);
                date = itemView.findViewById(R.id.news_card_date);
                content = itemView.findViewById(R.id.news_card_content);
                author = itemView.findViewById(R.id.news_card_author);
                configureContentWebView(content);
            }

            void bindContent(String rawContent) {
                content.loadDataWithBaseURL(
                        "https://api.battlylauncher.com/",
                        NewsContentFormatter.toHtml(rawContent),
                        "text/html",
                        "UTF-8",
                        null);
            }
        }

        private static void configureContentWebView(WebView webView) {
            webView.setBackgroundColor(0x00000000);
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(false);
            settings.setDomStorageEnabled(false);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setBlockNetworkImage(false);
            settings.setLoadsImagesAutomatically(true);
            settings.setLoadWithOverviewMode(true);
            settings.setUseWideViewPort(true);
            webView.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return openNewsLink(view, request == null ? null : request.getUrl());
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    return openNewsLink(view, Tools.isValidString(url) ? Uri.parse(url) : null);
                }

                private boolean openNewsLink(WebView view, Uri uri) {
                    if (uri == null) {
                        return true;
                    }
                    String scheme = uri.getScheme();
                    if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                        view.getContext().startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    }
                    return true;
                }
            });
        }
    }

    private static final class NewsContentFormatter {
        private static final Pattern HTML_TAG_PATTERN = Pattern.compile("(?is)<\\s*[a-z][^>]*>");
        private static final Pattern SCRIPT_PATTERN = Pattern.compile("(?is)<script\\b[^>]*>.*?</script>");
        private static final Pattern EVENT_HANDLER_PATTERN = Pattern.compile("(?is)\\s+on[a-z]+\\s*=\\s*(['\"]).*?\\1");
        private static final Pattern EVENT_HANDLER_UNQUOTED_PATTERN = Pattern.compile("(?is)\\s+on[a-z]+\\s*=\\s*[^\\s>]+");
        private static final Pattern MARKDOWN_IMAGE_PATTERN = Pattern.compile("!\\[([^\\]]*)\\]\\((https?://[^\\s)]+)\\)");
        private static final Pattern MARKDOWN_LINK_PATTERN = Pattern.compile("(?<!!)" + "\\[([^\\]]+)\\]\\((https?://[^\\s)]+)\\)");
        private static final Pattern MARKDOWN_BOLD_PATTERN = Pattern.compile("\\*\\*([^*]+)\\*\\*");

        static String toHtml(String rawContent) {
            String body = rawContent == null ? "" : rawContent.trim();
            if (!HTML_TAG_PATTERN.matcher(body).find()) {
                body = escapeHtml(body);
                body = MARKDOWN_IMAGE_PATTERN.matcher(body).replaceAll("<img alt=\"$1\" src=\"$2\">");
                body = MARKDOWN_LINK_PATTERN.matcher(body).replaceAll("<a href=\"$2\">$1</a>");
                body = MARKDOWN_BOLD_PATTERN.matcher(body).replaceAll("<strong>$1</strong>");
                body = body.replace("\r\n", "\n").replace("\n", "<br>");
            }
            body = sanitizeHtml(body);
            return "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                    + "<style>"
                    + "html,body{margin:0;padding:0;background:transparent;color:#dcecf6;font:700 12px sans-serif;line-height:1.38;}"
                    + "p{margin:0 0 8px;} span{line-height:1.38;} strong,b{color:#f3faff;} "
                    + "img{display:block;max-width:100%;height:auto;border-radius:12px;margin:10px 0;}"
                    + "a{color:#8debd9;text-decoration:none;font-weight:800;}"
                    + "a.button,.button{display:inline-block;margin-top:10px;padding:9px 14px;border-radius:18px;background:#8debd9;color:#102b31;}"
                    + "</style></head><body>" + body + "</body></html>";
        }

        private static String sanitizeHtml(String html) {
            String sanitized = SCRIPT_PATTERN.matcher(html).replaceAll("");
            sanitized = EVENT_HANDLER_PATTERN.matcher(sanitized).replaceAll("");
            sanitized = EVENT_HANDLER_UNQUOTED_PATTERN.matcher(sanitized).replaceAll("");
            sanitized = sanitized.replaceAll("(?i)javascript\\s*:", "");
            return sanitized;
        }

        private static String escapeHtml(String value) {
            return value.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#39;");
        }
    }
}
