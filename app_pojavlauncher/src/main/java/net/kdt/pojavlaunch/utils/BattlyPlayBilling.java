package net.kdt.pojavlaunch.utils;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.value.MinecraftAccount;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

public final class BattlyPlayBilling {
    private static final String PRODUCT = "battly_plus";
    private static final String API = "https://api.battlylauncher.com/api/mobile/plus/google-play";
    private static final Uri PLAY_SUBSCRIPTIONS = Uri.parse("https://play.google.com/store/account/subscriptions");
    private final Activity activity;
    private final String username;
    private final String token;
    private final BillingClient client;
    private final Runnable onVerified;
    private boolean closed;
    private JSONObject status;
    private BattlyPlusDialog dialog;
    private int offerRequest;

    public static boolean supported() {
        return "gplay".equals(BuildConfig.BUILD_TYPE);
    }

    public static void open(Activity activity) {
        open(activity, null);
    }

    public static void open(Activity activity, Runnable onVerified) {
        if (!supported() || BattlyOfflineMode.isOffline(activity)) {
            Toast.makeText(activity, R.string.battly_play_unavailable, Toast.LENGTH_LONG).show();
            return;
        }
        MinecraftAccount account = PojavProfile.serviceProfile(activity);
        if (account == null || !account.isBattly() || account.accessToken == null
                || account.accessToken.trim().length() < 32) {
            Toast.makeText(activity, R.string.battlyworlds_login_required, Toast.LENGTH_LONG).show();
            return;
        }
        new BattlyPlayBilling(activity, account, onVerified).start();
    }

    private BattlyPlayBilling(Activity activity, MinecraftAccount account, Runnable onVerified) {
        this.activity = activity;
        this.onVerified = onVerified;
        username = account.username;
        token = account.accessToken.trim();
        client = BillingClient.newBuilder(activity.getApplicationContext())
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .setListener((result, purchases) -> activity.runOnUiThread(() -> {
                    if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                        process(purchases, false, true);
                    } else if (result.getResponseCode() == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                        restore(false);
                    } else if (result.getResponseCode() != BillingClient.BillingResponseCode.USER_CANCELED) {
                        message(R.string.battly_play_unavailable);
                    }
                })).build();
    }

    private void start() {
        dialog = new BattlyPlusDialog(activity);
        dialog.setOnDismissListener(ignored -> { closed = true; client.endConnection(); });
        dialog.show();
        PojavApplication.sExecutorService.execute(() -> {
            JSONObject reply = request("/status", null);
            boolean synced = BattlyPlusManager.updateFromPlayStatus(activity, username, reply);
            activity.runOnUiThread(() -> {
                if (synced && onVerified != null) onVerified.run();
                if (!visible()) return;
                if (reply == null || !reply.optBoolean("available") || !PRODUCT.equals(reply.optString("productId"))) {
                    message(R.string.battly_play_unavailable);
                    return;
                }
                status = reply;
                if (status.optBoolean("playManaged")) showManage();
                client.startConnection(new BillingClientStateListener() {
                    @Override public void onBillingSetupFinished(BillingResult result) {
                        activity.runOnUiThread(() -> {
                            if (!visible()) return;
                            if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                                if (!status.optBoolean("playManaged")) message(R.string.battly_play_unavailable);
                                return;
                            }
                            dialog.restore.setEnabled(true);
                            dialog.restore.setOnClickListener(v -> restore(true));
                            restore(false);
                        });
                    }
                    @Override public void onBillingServiceDisconnected() { }
                });
            });
        });
    }

    private void restore(boolean requested) {
        if (closed) return;
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS).build(), (result, purchases) ->
                activity.runOnUiThread(() -> {
                    if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) process(purchases, requested, false);
                    else if (!status.optBoolean("playManaged")) message(R.string.battly_play_unavailable);
                }));
    }

    private void process(List<Purchase> purchases, boolean requested, boolean purchaseEvent) {
        ++offerRequest;
        for (Purchase purchase : purchases) {
            if (!purchase.getProducts().contains(PRODUCT)) continue;
            if (purchase.getPurchaseState() == Purchase.PurchaseState.PENDING) {
                message(R.string.battly_play_pending);
                if (visible()) dialog.clearOffers();
                return;
            }
            if (purchase.getPurchaseState() != Purchase.PurchaseState.PURCHASED) continue;
            if (visible()) dialog.clearOffers();
            PojavApplication.sExecutorService.execute(() -> {
                JSONObject reply = request("/verify", purchase.getPurchaseToken());
                boolean synced = BattlyPlusManager.updateFromPlayStatus(activity, username, reply);
                activity.runOnUiThread(() -> {
                    if (synced && onVerified != null) onVerified.run();
                    if (!visible()) return;
                    if (reply == null) message(R.string.battly_play_verify_error);
                    else {
                        boolean newlyActivated = purchaseEvent && status != null && !status.optBoolean("premium");
                        status = reply;
                        if (reply.optBoolean("playManaged")) {
                            showManage();
                            loadOffer();
                            if (synced && Boolean.TRUE.equals(BattlyPlusManager.playStatusPremium(reply))
                                    && BattlyPlusManager.sameAccount(PojavProfile.serviceProfile(activity), username)
                                    && BattlyPlusManager.isPlus(activity)) {
                                BattlyPlusCelebration.show(dialog.findViewById(android.R.id.content),
                                        username, newlyActivated, null);
                            }
                            if (requested && reply.optBoolean("premium")) {
                                Toast.makeText(activity, R.string.battly_play_restored, Toast.LENGTH_SHORT).show();
                            }
                        }
                        else message(R.string.battly_play_unavailable);
                    }
                });
            });
            return;
        }
        if (!visible()) return;
        if (status.optBoolean("playManaged")) { showManage(); loadOffer(); return; }
        if (status.optBoolean("premium")) {
            dialog.clearOffers();
            message(R.string.battly_play_already_plus);
            return;
        }
        if (requested) Toast.makeText(activity, R.string.battly_play_no_purchase, Toast.LENGTH_SHORT).show();
        loadOffer();
    }

    private void loadOffer() {
        final int request = ++offerRequest;
        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT).setProductType(BillingClient.ProductType.SUBS).build();
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(product)).build(), (result, details) ->
                activity.runOnUiThread(() -> {
                    if (!visible() || request != offerRequest) return;
                    boolean managed = status.optBoolean("playManaged");
                    if (result.getResponseCode() != BillingClient.BillingResponseCode.OK
                            || details.getProductDetailsList().isEmpty()) {
                        if (!managed) {
                            dialog.clearOffers();
                            message(R.string.battly_play_unavailable);
                        }
                        return;
                    }
                    ProductDetails item = details.getProductDetailsList().get(0);
                    String[] prices = new String[2];
                    Runnable[] actions = new Runnable[2];
                    int current = -1;
                    if (item.getSubscriptionOfferDetails() != null) {
                        for (ProductDetails.SubscriptionOfferDetails plan : item.getSubscriptionOfferDetails()) {
                            if (plan.getOfferId() != null) continue;
                            List<ProductDetails.PricingPhase> phases = plan.getPricingPhases().getPricingPhaseList();
                            if (phases.size() != 1) continue;
                            ProductDetails.PricingPhase phase = phases.get(0);
                            if (phase.getRecurrenceMode() != ProductDetails.RecurrenceMode.INFINITE_RECURRING) continue;
                            int i = "P1M".equals(phase.getBillingPeriod()) ? 0
                                    : "P1Y".equals(phase.getBillingPeriod()) ? 1 : -1;
                            if (i < 0) continue;
                            prices[i] = phase.getFormattedPrice();
                            actions[i] = () -> purchase(item, plan);
                            if (plan.getBasePlanId().equals(status.optString("basePlanId"))) current = i;
                        }
                    }
                    if (prices[0] == null && prices[1] == null) {
                        if (!managed) { dialog.clearOffers(); message(R.string.battly_play_unavailable); }
                        return;
                    }
                    dialog.offers(prices[0], prices[1], actions[0], actions[1], current);
                }));
    }

    private void purchase(ProductDetails item, ProductDetails.SubscriptionOfferDetails plan) {
        if (!visible() || status.optBoolean("playManaged") || status.optBoolean("premium")) return;
        MinecraftAccount current = PojavProfile.serviceProfile(activity);
        if (current == null || !current.isBattly() || !token.equals(current.accessToken)) {
            message(R.string.battlyworlds_login_required);
            return;
        }
        BillingFlowParams.ProductDetailsParams chosen = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(item).setOfferToken(plan.getOfferToken()).build();
        BillingResult result = client.launchBillingFlow(activity, BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(chosen))
                .setObfuscatedAccountId(status.optString("accountKey"))
                .build());
        if (result.getResponseCode() == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) restore(true);
        else if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) message(R.string.battly_play_unavailable);
    }

    private void showManage() {
        dialog.manage(() -> {
            Uri subscriptionPage = PLAY_SUBSCRIPTIONS.buildUpon()
                    .appendQueryParameter("sku", PRODUCT)
                    .appendQueryParameter("package", activity.getPackageName())
                    .build();
            Intent subscriptions = new Intent(Intent.ACTION_VIEW, subscriptionPage);
            try {
                activity.startActivity(new Intent(subscriptions).setPackage("com.android.vending"));
            } catch (ActivityNotFoundException noPlayStore) {
                try { activity.startActivity(subscriptions); }
                catch (ActivityNotFoundException noBrowser) { message(R.string.battly_play_unavailable); }
            }
        });
    }

    private boolean visible() {
        return !closed && dialog.isShowing() && !activity.isFinishing() && !activity.isDestroyed();
    }

    private void message(int id) {
        if (visible()) dialog.message(id);
    }

    private JSONObject request(String suffix, String purchaseToken) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(API + suffix).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            if (purchaseToken != null) {
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                byte[] body = new JSONObject().put("purchaseToken", purchaseToken).toString().getBytes(StandardCharsets.UTF_8);
                try (java.io.OutputStream stream = conn.getOutputStream()) { stream.write(body); }
            }
            if (conn.getResponseCode() != 200) return null;
            try (InputStream stream = conn.getInputStream(); ByteArrayOutputStream body = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[2048];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    if (body.size() + count > 32768) return null;
                    body.write(buffer, 0, count);
                }
                return new JSONObject(new String(body.toByteArray(), StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
