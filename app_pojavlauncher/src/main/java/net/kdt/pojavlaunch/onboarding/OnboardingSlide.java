package net.kdt.pojavlaunch.onboarding;

import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.utils.CreatorCampaign;

public class OnboardingSlide {
    final CreatorCampaign creator;

    OnboardingSlide(CreatorCampaign creator) {
        this.creator = creator;
    }

    public int titleResId;
    public int descResId;
    public int iconResId;
    public int artworkResId;
    public boolean isBackgroundSlide;
    public boolean isControlsSlide;
    public boolean isGameOptionsSlide;

    static OnboardingSlide news(int title, int description, int icon, int artwork) {
        OnboardingSlide slide = new OnboardingSlide(title, description, icon);
        slide.artworkResId = artwork;
        return slide;
    }

    public static OnboardingSlide gameOptions() {
        OnboardingSlide slide = new OnboardingSlide(R.string.onboarding_game_title,
                R.string.onboarding_game_desc, R.drawable.bui_sliders_horizontal);
        slide.isGameOptionsSlide = true;
        return slide;
    }

    public OnboardingSlide(int titleResId, int descResId, int iconResId) {
        this.creator = null;
        this.titleResId = titleResId;
        this.descResId = descResId;
        this.iconResId = iconResId;
        this.isBackgroundSlide = false;
        this.isControlsSlide = false;
    }

    public static OnboardingSlide background(int titleResId, int descResId, int iconResId) {
        OnboardingSlide slide = new OnboardingSlide(titleResId, descResId, iconResId);
        slide.isBackgroundSlide = true;
        return slide;
    }

    public static OnboardingSlide controls(int titleResId, int descResId, int iconResId) {
        OnboardingSlide slide = new OnboardingSlide(titleResId, descResId, iconResId);
        slide.isControlsSlide = true;
        return slide;
    }
}
