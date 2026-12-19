package net.kdt.pojavlaunch.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;
import org.junit.Test;

public class BattlyPlusManagerTest {
    @Test
    public void offlineAccountIsNeverEligibleForBattlyPlus() {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "OfflinePlayer";
        account.accessToken = "0";

        assertFalse(BattlyPlusManager.isBattlyAccountEligible(account));
    }

    @Test
    public void battlyAccountCanUseStoredEntitlement() {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "BattlyPlayer";
        account.accessToken = "12345678901234567890123456789012";
        account.isMicrosoft = false;

        assertTrue(BattlyPlusManager.isBattlyAccountEligible(account));
    }

    @Test
    public void microsoftAccountIsNotBattlyPlusEligible() {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "JavaOwner";
        account.accessToken = "12345678901234567890123456789012";
        account.isMicrosoft = true;

        assertFalse(BattlyPlusManager.isBattlyAccountEligible(account));
    }

    @Test
    public void premiumEntitlementBelongsOnlyToMatchingAccount() {
        MinecraftAccount account = new MinecraftAccount();
        account.username = "PremiumUser";
        account.accessToken = "12345678901234567890123456789012";

        assertTrue(BattlyPlusManager.sameAccount(account, "premiumuser"));
        assertFalse(BattlyPlusManager.sameAccount(account, "AnotherUser"));
    }

    @Test
    public void premiumCacheKeyIsStableAcrossUsernameCaseAndWhitespace() {
        assertEquals(BattlyPlusManager.premiumPreferenceKey("Mykam"),
                BattlyPlusManager.premiumPreferenceKey("  myKAM  "));
    }

    @Test
    public void mobileStatusUsesTheEffectiveEntitlement() throws Exception {
        assertEquals(Boolean.TRUE, BattlyPlusManager.mobileStatusPremium(
                new JSONObject("{\"ok\":true,\"premium\":true,\"data\":{\"premium\":false}}")));
        assertEquals(Boolean.FALSE, BattlyPlusManager.mobileStatusPremium(
                new JSONObject("{\"ok\":true,\"premium\":false}")));
        assertNull(BattlyPlusManager.mobileStatusPremium(
                new JSONObject("{\"ok\":false,\"premium\":false}")));
        assertNull(BattlyPlusManager.mobileStatusPremium(new JSONObject("{\"status\":400}")));
    }

    @Test
    public void playStatusDoesNotConfuseBillingAvailabilityWithEntitlement() throws Exception {
        assertEquals(Boolean.TRUE, BattlyPlusManager.playStatusPremium(
                new JSONObject("{\"productId\":\"battly_plus\",\"available\":false,\"premium\":true}")));
        assertEquals(Boolean.FALSE, BattlyPlusManager.playStatusPremium(
                new JSONObject("{\"productId\":\"battly_plus\",\"available\":true,\"premium\":false}")));
        assertNull(BattlyPlusManager.playStatusPremium(
                new JSONObject("{\"productId\":\"other\",\"premium\":true}")));
        assertNull(BattlyPlusManager.playStatusPremium(
                new JSONObject("{\"productId\":\"battly_plus\",\"premium\":\"true\"}")));
    }
}
