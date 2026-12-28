package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;
import com.zerogen3.relay.ui.WizardActivity;

/** Installation guidée : étapes avec coche et bouton, puis l'assistant. */
final class SetupCard extends Card {
  private final LinearLayout rows;
  private final SetupStep[] steps;
  private int done;
  private int total;

  SetupCard(Activity a, LinearLayout col, boolean local, boolean iphone) {
    super(a, col);
    rows = Ui.vbox(a);
    root.addView(rows);
    steps = SetupSteps.all(a, local, iphone);
    for (int i = 0; i < steps.length; i++) {
      addStep(i + 1, steps[i]);
    }
    root.addView(
        Ui.button(
            a,
            t("Relancer l'assistant", "Run setup again"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                activity.startActivity(new Intent(activity, WizardActivity.class));
                activity.finish();
              }
            }));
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
    done = 0;
    total = 0;
    for (SetupStep p : steps) {
      boolean d = show(p);
      if (!p.optional()) {
        total++;
        done += d ? 1 : 0;
      }
    }
  }

  @Override
  String summary() {
    return done + "/" + total + (alert() ? "" : t(" : tout est prêt", ": all ready"));
  }

  @Override
  boolean alert() {
    return done < total;
  }
}
