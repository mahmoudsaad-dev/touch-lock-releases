package com.mahmoud.touchlock;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.AcknowledgePurchaseResponseListener;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.ProductDetailsResponseListener;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesResponseListener;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryProductDetailsResult;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Google Play Billing for the one subscription (Premium.PRODUCT_ID) with two base plans.
 * Only used when the paywall is on (the Google Play build).
 */
final class Billing implements PurchasesUpdatedListener {

    /** One base plan as Google offers it to this user right now. */
    static final class Plan {
        String basePlanId;
        /** Price after any trial, formatted by Google in the user's currency. */
        String price = "";
        /** ISO 8601 period of that price, P1M or P1Y. */
        String period = "";
        /** Google still offers this user the free trial. */
        boolean trial;
        String offerToken;
        ProductDetails details;
    }

    interface Listener {
        /** Prices arrived (or failed: empty list). */
        void onPlans(List<Plan> plans);

        /** Subscription state changed; read Premium.active / Premium.pending. */
        void onState();

        void onError(String message);
    }

    private static Billing instance;

    static synchronized Billing get(Context c) {
        if (instance == null) {
            instance = new Billing(c.getApplicationContext());
        }
        return instance;
    }

    private final Context app;
    private final BillingClient client;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Runnable> waiting = new ArrayList<>();
    private boolean connecting;
    private Listener listener;

    private Billing(Context app) {
        this.app = app;
        client = BillingClient.newBuilder(app)
                .setListener(this)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts()
                        .build())
                .enableAutoServiceReconnection()
                .build();
    }

    void setListener(Listener l) {
        listener = l;
    }

    /** Runs the task once Google Play is connected. */
    private void connected(final Runnable task) {
        if (client.isReady()) {
            task.run();
            return;
        }
        waiting.add(task);
        if (connecting) {
            return;
        }
        connecting = true;
        client.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(final BillingResult result) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        connecting = false;
                        List<Runnable> tasks = new ArrayList<>(waiting);
                        waiting.clear();
                        if (result.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                            for (Runnable t : tasks) {
                                t.run();
                            }
                        } else {
                            error("جوجل بلاي مش متاح دلوقتي على الموبايل ده.");
                        }
                    }
                });
            }

            @Override
            public void onBillingServiceDisconnected() {
                // enableAutoServiceReconnection() reconnects on the next call.
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        connecting = false;
                    }
                });
            }
        });
    }

    /** Asks Google which subscriptions this account has now. Restore uses the same call. */
    void refresh() {
        connected(new Runnable() {
            @Override
            public void run() {
                client.queryPurchasesAsync(
                        QueryPurchasesParams.newBuilder()
                                .setProductType(BillingClient.ProductType.SUBS)
                                .build(),
                        new PurchasesResponseListener() {
                            @Override
                            public void onQueryPurchasesResponse(final BillingResult result,
                                                                 final List<Purchase> purchases) {
                                main.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (result.getResponseCode()
                                                == BillingClient.BillingResponseCode.OK) {
                                            apply(purchases);
                                        }
                                        // Otherwise keep the last known answer (no network).
                                    }
                                });
                            }
                        });
            }
        });
    }

    /** Reads both base plans with the prices Google shows this user. */
    void loadPlans() {
        connected(new Runnable() {
            @Override
            public void run() {
                List<QueryProductDetailsParams.Product> products = new ArrayList<>();
                products.add(QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(Premium.PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build());
                client.queryProductDetailsAsync(
                        QueryProductDetailsParams.newBuilder().setProductList(products).build(),
                        new ProductDetailsResponseListener() {
                            @Override
                            public void onProductDetailsResponse(final BillingResult result,
                                                                 final QueryProductDetailsResult r) {
                                main.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        List<Plan> plans = new ArrayList<>();
                                        if (result.getResponseCode()
                                                == BillingClient.BillingResponseCode.OK && r != null) {
                                            for (ProductDetails d : r.getProductDetailsList()) {
                                                plans.addAll(plansOf(d));
                                            }
                                        }
                                        if (listener != null) {
                                            listener.onPlans(plans);
                                        }
                                        if (plans.isEmpty()) {
                                            error("مقدرتش أجيب أسعار الاشتراك من جوجل بلاي.");
                                        }
                                    }
                                });
                            }
                        });
            }
        });
    }

    private static List<Plan> plansOf(ProductDetails d) {
        List<Plan> out = new ArrayList<>();
        List<ProductDetails.SubscriptionOfferDetails> offers = d.getSubscriptionOfferDetails();
        if (offers == null) {
            return out;
        }
        String[] ids = {Premium.PLAN_MONTHLY, Premium.PLAN_YEARLY};
        for (String id : ids) {
            ProductDetails.SubscriptionOfferDetails base = null;
            ProductDetails.SubscriptionOfferDetails trial = null;
            for (ProductDetails.SubscriptionOfferDetails o : offers) {
                if (!id.equals(o.getBasePlanId())) {
                    continue;
                }
                if (o.getOfferId() == null) {
                    base = o;
                } else if (hasFreePhase(o) && (trial == null
                        || Premium.OFFER_TRIAL.equals(o.getOfferId()))) {
                    // Google lists a trial offer only while this user may still have it.
                    trial = o;
                }
            }
            ProductDetails.SubscriptionOfferDetails pick = trial != null ? trial : base;
            if (pick == null) {
                continue;
            }
            Plan p = new Plan();
            p.basePlanId = id;
            p.details = d;
            p.offerToken = pick.getOfferToken();
            List<ProductDetails.PricingPhase> phases = pick.getPricingPhases().getPricingPhaseList();
            for (ProductDetails.PricingPhase ph : phases) {
                if (ph.getPriceAmountMicros() == 0) {
                    p.trial = true;
                }
            }
            if (!phases.isEmpty()) {
                ProductDetails.PricingPhase last = phases.get(phases.size() - 1);
                p.price = last.getFormattedPrice();
                p.period = last.getBillingPeriod();
            }
            out.add(p);
        }
        return out;
    }

    private static boolean hasFreePhase(ProductDetails.SubscriptionOfferDetails o) {
        for (ProductDetails.PricingPhase ph : o.getPricingPhases().getPricingPhaseList()) {
            if (ph.getPriceAmountMicros() == 0) {
                return true;
            }
        }
        return false;
    }

    /** Opens Google Play's own purchase sheet for the chosen plan. */
    void buy(Activity a, Plan plan) {
        List<BillingFlowParams.ProductDetailsParams> list = new ArrayList<>();
        list.add(BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(plan.details)
                .setOfferToken(plan.offerToken)
                .build());
        BillingResult r = client.launchBillingFlow(a,
                BillingFlowParams.newBuilder().setProductDetailsParamsList(list).build());
        if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) {
            error("مقدرتش أفتح صفحة الدفع. جرب تاني.");
        }
    }

    @Override
    public void onPurchasesUpdated(final BillingResult result, final List<Purchase> purchases) {
        main.post(new Runnable() {
            @Override
            public void run() {
                int code = result.getResponseCode();
                if (code == BillingClient.BillingResponseCode.OK && purchases != null) {
                    apply(purchases);
                } else if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                    refresh();
                } else if (code != BillingClient.BillingResponseCode.USER_CANCELED) {
                    error("الدفع ما كملش. جرب تاني.");
                }
            }
        });
    }

    /**
     * Grants access only for a PURCHASED subscription and acknowledges it once. A
     * PENDING one (for example cash at a shop) gives no access yet. Cancelled or expired
     * subscriptions are simply missing from Google's list, so access ends.
     */
    private void apply(List<Purchase> purchases) {
        boolean active = false;
        boolean pending = false;
        List<Purchase> list = purchases == null ? Collections.<Purchase>emptyList() : purchases;
        for (Purchase p : list) {
            if (!p.getProducts().contains(Premium.PRODUCT_ID)) {
                continue;
            }
            int state = p.getPurchaseState();
            if (state == Purchase.PurchaseState.PURCHASED) {
                active = true;
                if (!p.isAcknowledged()) {
                    acknowledge(p);
                }
            } else if (state == Purchase.PurchaseState.PENDING) {
                pending = true;
            }
        }
        Premium.save(app, active, pending && !active);
        if (active) {
            BubbleService.ensure(app);
        }
        if (listener != null) {
            listener.onState();
        }
    }

    private void acknowledge(Purchase p) {
        client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(),
                new AcknowledgePurchaseResponseListener() {
                    @Override
                    public void onAcknowledgePurchaseResponse(BillingResult r) {
                        // If it failed, the next refresh tries again; Google refunds
                        // purchases that stay unacknowledged for 3 days.
                    }
                });
    }

    private void error(String msg) {
        if (listener != null) {
            listener.onError(msg);
        }
    }
}
