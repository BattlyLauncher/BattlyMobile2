package net.kdt.pojavlaunch.onboarding;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.viewpager2.widget.ViewPager2;
import net.kdt.pojavlaunch.utils.CreatorCampaign;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.BattlyBackgrounds;
import net.kdt.pojavlaunch.utils.LauncherMotion;
import net.kdt.pojavlaunch.utils.LauncherUi;
import net.kdt.pojavlaunch.utils.LocaleUtils;

import java.util.ArrayList;
import java.util.List;

public class OnboardingActivity extends AppCompatActivity {
    @Override protected void attachBaseContext(Context base) {
        LocaleUtils.configureActivity(this);
        super.attachBaseContext(base);
    }

    public static final String EXTRA_WHATS_NEW = "battly_whats_new";
    private static final String PREF_WHATS_NEW_SEEN_PREFIX = "battly_whats_new_seen_";
    private static final String SETUP_24 = "battly_setup_2_4_completed";

    public static boolean needsSetup() {
        return !LauncherPreferences.DEFAULT_PREF.getBoolean(SETUP_24, false);
    }

    public static boolean needsNews() {
        return !LauncherPreferences.DEFAULT_PREF.getBoolean(getWhatsNewSeenPreferenceKey(), false);
    }

    public static String getWhatsNewSeenPreferenceKey() {
        return PREF_WHATS_NEW_SEEN_PREFIX + BuildConfig.VERSION_CODE;
    }

    private ViewPager2 viewPager;
    private OnboardingAdapter adapter;
    private LinearLayout dotsContainer;
    private ImageView backgroundView;
    private Button btnSkip, btnBack, btnNext;
    private View bottomBar;
    private View welcomeTransition;
    private View transitionCard;
    private ImageView transitionLogo;
    private List<OnboardingSlide> slides;
    private boolean finishingOnboarding;
    private boolean whatsNewMode;
    private final Runnable finishTransition = this::doFinishOnboarding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Fullscreen / immersive
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowInsetsControllerCompat insetsController =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        insetsController.hide(WindowInsetsCompat.Type.systemBars());
        insetsController.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);

        setContentView(R.layout.activity_battly_onboarding);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.onboarding_session), (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.systemBars());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        whatsNewMode = getIntent().getBooleanExtra(EXTRA_WHATS_NEW, false);

        backgroundView = findViewById(R.id.onboarding_background);
        viewPager = findViewById(R.id.onboarding_viewpager);
        dotsContainer = findViewById(R.id.onboarding_dots_container);
        btnSkip = findViewById(R.id.onboarding_btn_skip);
        btnBack = findViewById(R.id.onboarding_btn_back);
        btnNext = findViewById(R.id.onboarding_btn_next);
        styleAction(btnSkip, 0, LauncherUi.MUTED);
        styleAction(btnBack, 0xff203038, 0xffffffff);
        styleAction(btnNext, LauncherUi.MINT, 0xff09241e);
        bottomBar = findViewById(R.id.onboarding_bottom_bar);
        welcomeTransition = findViewById(R.id.onboarding_welcome_transition);
        transitionCard = findViewById(R.id.onboarding_transition_card);
        transitionLogo = findViewById(R.id.onboarding_transition_logo);
        if (whatsNewMode) {
            ((android.widget.TextView) findViewById(R.id.onboarding_transition_title))
                    .setText(R.string.battly_whats_new_transition_title);
            ((android.widget.TextView) findViewById(R.id.onboarding_transition_desc))
                    .setText(R.string.battly_whats_new_transition_desc);
        }
        if (!whatsNewMode) BattlyBackgrounds.applySelectedBackground(this, backgroundView);

        setupSlides();

        adapter = new OnboardingAdapter(slides, this);
        viewPager.setAdapter(adapter);
        setupDots();
        if (!whatsNewMode) {
            CreatorCampaign.load(this, () -> {
                CreatorCampaign campaign = CreatorCampaign.active(this);
                if (campaign == null || !campaign.hasOnboarding() || isFinishing() || isDestroyed()
                        || finishingOnboarding || viewPager.getCurrentItem() >= slides.size() - 1) return;
                adapter.insertCreator(campaign);
                setupDots();
            });
        }

        updateButtons(viewPager.getCurrentItem());

        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateDots(position);
                updateButtons(position);
            }
        });

        btnSkip.setOnClickListener(v -> finishOnboarding());
        
        btnBack.setOnClickListener(v -> {
            if (viewPager.getCurrentItem() > 0) {
                viewPager.setCurrentItem(viewPager.getCurrentItem() - 1);
            }
        });

        btnNext.setOnClickListener(v -> {
            if (viewPager.getCurrentItem() + 1 < slides.size()) {
                viewPager.setCurrentItem(viewPager.getCurrentItem() + 1);
            } else {
                finishOnboarding();
            }
        });
    }

    private void setupSlides() {
        slides = new ArrayList<>();
        if (whatsNewMode) {
            slides.add(OnboardingSlide.news(R.string.battly_whats_new_title,
                    R.string.battly_whats_new_desc, R.drawable.logo, R.drawable.bg_battly_custom_03));
            boolean replayAvailable = android.os.Build.VERSION.SDK_INT >= 24;
            slides.add(OnboardingSlide.news(
                    replayAvailable ? R.string.battly_whats_new_replay_title : R.string.battly_whats_new_studio_title,
                    replayAvailable ? R.string.battly_whats_new_replay_desc : R.string.battly_whats_new_studio_desc,
                    R.drawable.bui_skins, R.drawable.battly_valley));
            slides.add(OnboardingSlide.news(R.string.battly_whats_new_worlds_title,
                    R.string.battly_whats_new_worlds_desc, R.drawable.minecraft_grass_block, R.drawable.bg_battly_custom_04));
            slides.add(OnboardingSlide.news(R.string.battly_whats_new_workspace_title,
                    R.string.battly_whats_new_workspace_desc, R.drawable.minecraft_chest, R.drawable.bg_battly_custom_02));
            slides.add(OnboardingSlide.news(R.string.battly_whats_new_controllers_title,
                    R.string.battly_whats_new_controllers_desc, R.drawable.ic_battly_gamepad_line, R.drawable.bg_battly_custom_08));
            slides.add(OnboardingSlide.news(R.string.battly_whats_new_native_title,
                    R.string.battly_whats_new_native_desc, R.drawable.minecraft_tnt, R.drawable.bg_battly_custom_07));
            return;
        }
        slides.add(new OnboardingSlide(R.string.onboarding_welcome_title, R.string.onboarding_welcome_desc, R.drawable.logo));
        slides.add(OnboardingSlide.gameOptions());
        slides.add(new OnboardingSlide(R.string.onboarding_library_title, R.string.onboarding_library_desc, R.drawable.minecraft_bookshelf));
        slides.add(new OnboardingSlide(R.string.onboarding_versions_title, R.string.onboarding_versions_desc, R.drawable.minecraft_book));
        slides.add(new OnboardingSlide(R.string.onboarding_profiles_title, R.string.onboarding_profiles_desc, R.drawable.minecraft_oak_sign));
        slides.add(OnboardingSlide.controls(R.string.onboarding_controls_title, R.string.onboarding_controls_desc, R.drawable.ic_battly_gamepad_line));
        slides.add(OnboardingSlide.background(R.string.onboarding_background_title, R.string.onboarding_background_desc, R.drawable.minecraft_filled_map));
        slides.add(new OnboardingSlide(R.string.onboarding_finish_title, R.string.onboarding_finish_desc, R.drawable.minecraft_diamond_pickaxe));
    }

    public ImageView getBackgroundPreview() {
        return backgroundView;
    }

    private void styleAction(Button button, int fill, int textColor) {
        button.setSingleLine(false);
        button.setTextColor(textColor);
        button.setBackgroundTintList(null);
        button.setBackground(LauncherUi.shape(this, fill, 0, 6));
        int horizontal = LauncherUi.dp(this, 12);
        int vertical = LauncherUi.dp(this, 8);
        button.setPadding(horizontal, vertical, horizontal, vertical);
        LauncherMotion.press(button);
    }

    private void setupDots() {
        dotsContainer.removeAllViews();
        for (int i = 0; i < slides.size(); i++) {
            LinearLayout.LayoutParams segment = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) segment.setMarginStart(LauncherUi.dp(this, 3));
            dotsContainer.addView(new View(this), segment);
        }
        updateDots(viewPager.getCurrentItem());
    }

    private void updateDots(int position) {
        for (int i = 0; i < dotsContainer.getChildCount(); i++) {
            dotsContainer.getChildAt(i).setBackgroundColor(i == position
                    ? LauncherUi.MINT : i < position ? 0xff477b70 : 0xff314149);
        }
    }

    private void updateButtons(int position) {
        if (position == 0) {
            btnBack.setVisibility(View.GONE);
            btnSkip.setVisibility(View.VISIBLE);
            btnNext.setText(whatsNewMode ? R.string.onboarding_action_next : R.string.onboarding_action_start);
        } else if (position == slides.size() - 1) {
            btnBack.setVisibility(View.VISIBLE);
            btnSkip.setVisibility(View.GONE);
            btnNext.setText(whatsNewMode
                    ? R.string.battly_update_video_continue
                    : needsSetup() ? R.string.battly_whats_new_action_start : R.string.onboarding_action_enter);
        } else {
            btnBack.setVisibility(View.VISIBLE);
            btnSkip.setVisibility(View.VISIBLE);
            btnNext.setText(R.string.onboarding_action_next);
        }
    }

    private void finishOnboarding() {
        if (finishingOnboarding) {
            return;
        }
        finishingOnboarding = true;
        btnSkip.setEnabled(false);
        btnBack.setEnabled(false);
        btnNext.setEnabled(false);
        playWelcomeTransition();
        welcomeTransition.postDelayed(finishTransition, 1250);
    }

    private void playWelcomeTransition() {
        if (welcomeTransition == null) {
            return;
        }

        welcomeTransition.setVisibility(View.VISIBLE);
        welcomeTransition.setAlpha(0f);
        if (transitionCard != null) {
            transitionCard.setAlpha(0f);
            transitionCard.setScaleX(0.9f);
            transitionCard.setScaleY(0.9f);
            transitionCard.setTranslationY(LauncherUi.dp(this, 12));
        }
        if (transitionLogo != null) {
            transitionLogo.setAlpha(0f);
            transitionLogo.setScaleX(0.72f);
            transitionLogo.setScaleY(0.72f);
            transitionLogo.setRotation(-8f);
        }

        viewPager.animate().alpha(0f).setDuration(220).start();
        bottomBar.animate().alpha(0f).translationY(bottomBar.getHeight() / 3f).setDuration(220).start();
        welcomeTransition.animate().alpha(1f).setDuration(260).start();

        if (transitionCard != null) {
            transitionCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setStartDelay(120)
                    .setDuration(420)
                    .start();
        }
        if (transitionLogo != null) {
            transitionLogo.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .rotation(0f)
                    .setStartDelay(180)
                    .setDuration(500)
                    .start();
        }
    }

    @Override
    protected void onDestroy() {
        welcomeTransition.removeCallbacks(finishTransition);
        super.onDestroy();
    }

    private void doFinishOnboarding() {
        if (isFinishing() || isDestroyed()) return;
        SharedPreferences.Editor prefs = LauncherPreferences.DEFAULT_PREF.edit();
        if (whatsNewMode) {
            prefs.putBoolean(getWhatsNewSeenPreferenceKey(), true);
        } else {
            // Existing installs can already have seen the notes for this build.
            if (needsSetup()) prefs.remove(getWhatsNewSeenPreferenceKey());
            LauncherPreferences.PREF_BATTLY_ONBOARDING_COMPLETED = true;
            prefs.putBoolean("battly_onboarding_completed", true).putBoolean(SETUP_24, true);
        }
        prefs.apply();
        setResult(RESULT_OK);
        finish();
    }
}
