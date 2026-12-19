package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;

public class BattlyUpdateVideoDialogTest {
    @Test
    public void spanishIsSelectedByLanguageNotRegion() {
        for (String tag : new String[]{"es", "es-419", "es-MX", "es-ES", "es-US", "es-AR"}) {
            assertTrue(tag, BattlyUpdateVideoDialog.videoUrl(Locale.forLanguageTag(tag))
                    .endsWith("battly-mobile-v2.4-estreno-es.mp4"));
        }
    }

    @Test
    public void allOtherLanguagesAndMissingLocalesUseEnglish() {
        for (String tag : new String[]{"en", "en-ES", "ca-ES", "pt-BR", "fr-FR", "ja-JP", "und"}) {
            assertTrue(tag, BattlyUpdateVideoDialog.videoUrl(Locale.forLanguageTag(tag))
                    .endsWith("battly-mobile-v2.4-estreno-en.mp4"));
        }
        assertTrue(BattlyUpdateVideoDialog.videoUrl(null).endsWith("-en.mp4"));
    }
}
