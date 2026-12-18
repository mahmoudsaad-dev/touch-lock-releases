package com.mahmoud.touchlock;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * The subscription screen. In the Google Play build it sells the subscription and is the
 * only screen while there is none. In test builds (paywall off) it only shows the screen,
 * with no billing calls, and says this copy is open.
 */
public class PaywallActivity extends Activity {

    private LinearLayout root;
    private LinearLayout plansBox;
    private Button buyButton;
    private TextView terms;
    private TextView status;
    private final List<Billing.Plan> plans = new ArrayList<>();
    private Billing.Plan chosen;
    private boolean enforced;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        enforced = Premium.enforced(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(28));
        scroll.addView(root);
        setContentView(scroll);
        Ui.fitSystemBars(scroll);

        if (Premium.active(this) || !enforced) {
            root.addView(Ui.topBar(this, "الاشتراك"));
        }

        TextView title = Ui.text(this, "قفل اللمس كامل", 26, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, Ui.full(this, 18));
        TextView sub = Ui.text(this, "جرّبه ٧ أيام ببلاش، وبعدها اشتراك شهري أو سنوي.", 15, Ui.SUB, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub, Ui.full(this, 6));

        LinearLayout perks = Ui.card(this);
        String[] lines = {
                "القفل الأسود والقفل الشفاف من الزرار العائم",
                "القفل بالشروط لمدة محددة",
                "كل طرق الفك: الصوت، الركن، الرقم السري، البصمة",
                "قفل جزء من الشاشة وتجربة القفل"
        };
        for (String s : lines) {
            perks.addView(Ui.text(this, "✔  " + s, 15, Ui.TEXT, false), Ui.full(this, 6));
        }
        root.addView(perks, Ui.full(this, 18));

        status = Ui.text(this, "", 14, Ui.WARN, false);
        status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);
        root.addView(status, Ui.full(this, 14));

        plansBox = new LinearLayout(this);
        plansBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(plansBox, Ui.full(this, 8));

        buyButton = Ui.button(this, "ابدأ التجربة المجانية ٧ أيام", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                buy();
            }
        });
        root.addView(buyButton, Ui.full(this, 16));

        terms = Ui.text(this, "", 12, Ui.MUTED, false);
        terms.setGravity(Gravity.CENTER);
        root.addView(terms, Ui.full(this, 8));

        Button restore = Ui.button(this, "عندي اشتراك، رجّعه", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!enforced) {
                    Toast.makeText(PaywallActivity.this, "النسخة دي مفتوحة من غير اشتراك.",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(PaywallActivity.this, "بدوّر على اشتراكك…", Toast.LENGTH_SHORT).show();
                Billing.get(PaywallActivity.this).refresh();
            }
        });
        root.addView(restore, Ui.full(this, 10));

        Button manage = Ui.button(this, "إدارة الاشتراك أو إلغاؤه", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://play.google.com/store/account/subscriptions?sku="
                                    + Premium.PRODUCT_ID + "&package=" + getPackageName())));
                } catch (Exception ignored) {
                }
            }
        });
        root.addView(manage, Ui.full(this, 10));

        if (!enforced) {
            showNote("النسخة دي مفتوحة للتجربة وكل حاجة فيها شغالة. الدفع بيشتغل في نسخة جوجل بلاي بس.");
            showPlansPreview();
            buyButton.setEnabled(false);
            buyButton.setAlpha(0.5f);
            return;
        }

        Billing billing = Billing.get(this);
        billing.setListener(new Billing.Listener() {
            @Override
            public void onPlans(List<Billing.Plan> list) {
                plans.clear();
                plans.addAll(list);
                chosen = null;
                for (Billing.Plan p : plans) {
                    if (Premium.PLAN_YEARLY.equals(p.basePlanId) || chosen == null) {
                        chosen = p;
                    }
                }
                drawPlans();
            }

            @Override
            public void onState() {
                showState();
            }

            @Override
            public void onError(String message) {
                showNote(message);
            }
        });
        drawPlans();
        showState();
        billing.loadPlans();
        billing.refresh();
    }

    @Override
    protected void onDestroy() {
        if (enforced) {
            try {
                Billing.get(this).setListener(null);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    private void showState() {
        if (Premium.active(this)) {
            Toast.makeText(this, "اشتراكك شغال ✔", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        } else if (Premium.pending(this)) {
            showNote("الدفع لسه مستني يكمل. أول ما جوجل يأكده التطبيق هيفتح.");
        }
    }

    private void showNote(String s) {
        status.setText(s);
        status.setVisibility(View.VISIBLE);
    }

    private void showPlansPreview() {
        plansBox.removeAllViews();
        plansBox.addView(planCard("شهري", "السعر بيظهر من جوجل بلاي", false, false, null));
        plansBox.addView(planCard("سنوي", "السعر بيظهر من جوجل بلاي", true, false, null), Ui.full(this, 10));
        terms.setText("الاشتراك بيتجدد لوحده، وتقدر تلغيه من جوجل بلاي في أي وقت.");
    }

    private void drawPlans() {
        plansBox.removeAllViews();
        if (plans.isEmpty()) {
            TextView wait = Ui.text(this, "بجيب الأسعار من جوجل بلاي…", 14, Ui.SUB, false);
            wait.setGravity(Gravity.CENTER);
            plansBox.addView(wait, Ui.full(this, 8));
            buyButton.setEnabled(false);
            buyButton.setAlpha(0.5f);
            terms.setText("");
            return;
        }
        boolean first = true;
        for (final Billing.Plan p : plans) {
            boolean yearly = Premium.PLAN_YEARLY.equals(p.basePlanId);
            View card = planCard(yearly ? "سنوي" : "شهري", p.price + " " + per(p.period),
                    p == chosen, p.trial, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            chosen = p;
                            drawPlans();
                        }
                    });
            plansBox.addView(card, Ui.full(this, first ? 0 : 10));
            first = false;
        }
        buyButton.setEnabled(chosen != null);
        buyButton.setAlpha(chosen != null ? 1f : 0.5f);
        if (chosen != null) {
            buyButton.setText(chosen.trial ? "ابدأ التجربة المجانية ٧ أيام" : "اشترك");
            terms.setText((chosen.trial ? "مجانًا ٧ أيام، وبعدها " : "")
                    + chosen.price + " " + per(chosen.period)
                    + "، والاشتراك بيتجدد لوحده لحد ما تلغيه."
                    + (chosen.trial ? " لو لغيته قبل ما الـ٧ أيام يخلصوا مش هتدفع حاجة." : "")
                    + " الإلغاء من جوجل بلاي في أي وقت.");
        }
    }

    private static String per(String period) {
        if ("P1Y".equals(period)) {
            return "في السنة";
        }
        if ("P1M".equals(period)) {
            return "في الشهر";
        }
        return "";
    }

    private View planCard(String name, String price, boolean selected, boolean trial,
                          View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = Ui.round(this, Ui.CARD, 18);
        bg.setStroke(dp(selected ? 2 : 1), selected ? Ui.BLUE : Ui.LINE);
        card.setBackground(bg);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.addView(Ui.text(this, name, 18, Ui.TEXT, true));
        card.addView(Ui.text(this, price, 15, Ui.SUB, false), Ui.full(this, 4));
        if (trial) {
            card.addView(Ui.text(this, "أول ٧ أيام ببلاش", 13, Ui.OK, true), Ui.full(this, 4));
        }
        if (l != null) {
            card.setOnClickListener(l);
        }
        return card;
    }

    private void buy() {
        if (!enforced || chosen == null) {
            return;
        }
        Billing.get(this).buy(this, chosen);
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
