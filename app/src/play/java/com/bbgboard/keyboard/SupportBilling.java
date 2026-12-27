package com.bbgboard.keyboard;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ConsumeParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * "Support bkey" one-time purchases through Google Play Billing. Exists only in the Google Play
 * build. The three products are consumable, so a person can support more than once.
 */
final class SupportBilling {
    // Product ids created in Google Play Console (Monetize > In-app products).
    static final String[] PRODUCT_IDS = {"support_1", "support_3", "support_5"};

    static boolean isAvailable() {
        return true;
    }

    private final Activity activity;
    private final SupportBillingListener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ProductDetails[] details = new ProductDetails[PRODUCT_IDS.length];
    private volatile BillingClient client;
    private volatile boolean destroyed;

    SupportBilling(Activity activity, SupportBillingListener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    void connect() {
        if (destroyed || client != null) return;
        BillingClient c = BillingClient.newBuilder(activity.getApplicationContext())
                .setListener((result, purchases) -> onPurchasesUpdated(result, purchases))
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        client = c;
        c.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult result) {
                if (destroyed) return;
                if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    consumeLeftovers();
                    queryProducts();
                } else {
                    fail(SupportBillingListener.FAIL_UNAVAILABLE);
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
                // Auto reconnection is on; nothing to do here.
            }
        });
    }

    void buy(int index) {
        BillingClient c = this.client;
        if (destroyed || c == null || index < 0 || index >= details.length || details[index] == null) {
            fail(SupportBillingListener.FAIL_UNAVAILABLE);
            return;
        }
        BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(details[index])
                                .build()))
                .build();
        BillingResult result = c.launchBillingFlow(activity, params);
        if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
            fail(SupportBillingListener.FAIL_ERROR);
        }
    }

    void destroy() {
        destroyed = true;
        BillingClient c = this.client;
        this.client = null;
        try {
            if (c != null) c.endConnection();
        } catch (Exception ignored) {
        }
    }

    private void queryProducts() {
        BillingClient c = this.client;
        if (destroyed || c == null) return;
        List<QueryProductDetailsParams.Product> list = new ArrayList<>();
        for (String id : PRODUCT_IDS) {
            list.add(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(id)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build());
        }
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder().setProductList(list).build();
        c.queryProductDetailsAsync(params, (result, queryResult) -> {
            if (destroyed) return;
            final String[] prices = new String[PRODUCT_IDS.length];
            if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                for (ProductDetails d : queryResult.getProductDetailsList()) {
                    int i = indexOf(d.getProductId());
                    if (i < 0) continue;
                    details[i] = d;
                    ProductDetails.OneTimePurchaseOfferDetails offer = d.getOneTimePurchaseOfferDetails();
                    if (offer != null) {
                        prices[i] = offer.getFormattedPrice();
                    } else {
                        List<ProductDetails.OneTimePurchaseOfferDetails> offers = d.getOneTimePurchaseOfferDetailsList();
                        if (offers != null && !offers.isEmpty()) prices[i] = offers.get(0).getFormattedPrice();
                    }
                }
            }
            main.post(() -> {
                if (!destroyed) listener.onPrices(prices);
            });
        });
    }

    /** A payment that went through but was never consumed (app closed first) would block buying
     *  that key again, so finish those quietly when connecting. */
    private void consumeLeftovers() {
        BillingClient c = this.client;
        if (destroyed || c == null) return;
        c.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
                (result, purchases) -> {
                    if (destroyed || result.getResponseCode() != BillingClient.BillingResponseCode.OK) return;
                    for (Purchase p : purchases) consume(p, false);
                });
    }

    private void onPurchasesUpdated(BillingResult result, List<Purchase> purchases) {
        if (destroyed) return;
        int code = result.getResponseCode();
        if (code == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (Purchase p : purchases) consume(p, true);
        } else if (code == BillingClient.BillingResponseCode.USER_CANCELED) {
            fail(SupportBillingListener.FAIL_CANCELED);
        } else {
            fail(SupportBillingListener.FAIL_ERROR);
        }
    }

    private void consume(Purchase purchase, final boolean announce) {
        BillingClient c = this.client;
        if (destroyed || c == null || purchase.getPurchaseState() != Purchase.PurchaseState.PURCHASED) return;
        final int index = purchase.getProducts().isEmpty() ? -1 : indexOf(purchase.getProducts().get(0));
        ConsumeParams params = ConsumeParams.newBuilder().setPurchaseToken(purchase.getPurchaseToken()).build();
        c.consumeAsync(params, (result, token) -> {
            if (destroyed || !announce) return;
            main.post(() -> {
                if (destroyed) return;
                if (result.getResponseCode() == BillingClient.BillingResponseCode.OK && index >= 0) {
                    listener.onPurchased(index);
                } else {
                    listener.onFailed(SupportBillingListener.FAIL_ERROR);
                }
            });
        });
    }

    private void fail(final int reason) {
        main.post(() -> {
            if (!destroyed) listener.onFailed(reason);
        });
    }

    private static int indexOf(String productId) {
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i].equals(productId)) return i;
        }
        return -1;
    }
}
