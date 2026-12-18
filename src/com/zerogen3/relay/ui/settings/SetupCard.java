package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;

/** Installation guidée : étapes avec coche et bouton, repliée quand tout est prêt. */
final class SetupCard extends Card {
  private final TextView head;
  private final LinearLayout rows;
  private final SetupStep[] steps;
  private boolean open = true;
  private boolean userToggled;

  SetupCard(Activity a, LinearLayout col, boolean local, boolean iphone) {
    super(a, col);
    LinearLayout ph = Ui.hbox(a);
    head = text(t("Installation", "Setup"), 16, true, Ui.TXT);
    ph.addView(head, half());
    final TextView chev = text("▾", 16, false, Ui.MUT);
    ph.addView(chev);
    ph.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            open = !open;
            userToggled = true;
            rows.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setText(open ? "▾" : "▸");
          }
        });
    root.addView(ph);
    rows = Ui.vbox(a);
    root.addView(rows);
    steps = SetupSteps.all(a, local, iphone);
    for (int i = 0; i < steps.length; i++) {
      addStep(i + 1, steps[i]);
    }
  }

  private void addStep(int n, final SetupStep p) {
    LinearLayout row = Ui.hbox(activity);
    row.setPadding(0, dp(10), 0, dp(10));
    p.mark = text("!", 18, true, Ui.WARN);
    p.mark.setGravity(Gravity.CENTER);
    row.addView(p.mark, new LinearLayout.LayoutParams(dp(28), -2));
    LinearLayout tb = Ui.vbox(activity);
    TextView tt = text(n + ". " + p.title, 15, true, Ui.TXT);
    tt.setPadding(0, 0, 0, 0);
    tb.addView(tt);
    p.sub = text(p.detail(), 12, false, Ui.MUT);
    p.sub.setPadding(0, 0, 0, 0);
    tb.addView(p.sub);
    row.addView(tb, half());
    p.btn =
        Ui.pill(
            activity,
            p.action(),
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                p.fix();
              }
            });
    row.addView(p.btn);
    rows.addView(row);
  }

  /** Coche, couleur et bouton d'une étape ; renvoie true si elle est faite. */
  private static boolean show(SetupStep p) {
    boolean d = p.done();
    boolean w = d && p.warn();
    boolean opt = !d && p.optional();
    p.mark.setText(d ? "✓" : opt ? "–" : "!");
    p.mark.setTextColor(opt ? Ui.MUT : w || !d ? Ui.WARN : Ui.OK);
    p.btn.setVisibility(d && !w ? View.GONE : View.VISIBLE);
    p.sub.setText(p.detail());
    return d;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    int ok = 0;
    int total = 0;
    for (SetupStep p : steps) {
      boolean d = show(p);
      if (!p.optional()) {
        total++;
        ok += d ? 1 : 0;
      }
    }
    boolean all = ok == total;
    head.setText(
        all
            ? t("Installation : tout est prêt ✓", "Setup: all ready ✓")
            : t("Installation : ", "Setup: ") + ok + "/" + total);
    head.setTextColor(all ? Ui.OK : Ui.TXT);
    if (!userToggled) {
      open = !all;
      rows.setVisibility(open ? View.VISIBLE : View.GONE);
    }
  }
}
