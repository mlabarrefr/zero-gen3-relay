package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.widget.LinearLayout;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.Ui;

/** Luminosité minimale de ce téléphone. */
final class DimCard extends Card {
  DimCard(Activity a, LinearLayout col) {
    super(a, col);
    root.addView(
        Ui.toggle(
            a,
            t(
                "Luminosité minimale (économise la batterie, limite la chaleur)",
                "Minimum brightness (saves battery, less heat)"),
            Checks.dimWanted(a),
            new Ui.Pick() {
              @Override
              public void on(String v) {
                Checks.setDim(activity, "1".equals(v));
                RelayService s = service();
                if (s != null) {
                  s.applyBrightness();
                }
                activity.recreate(); // étape d'installation liée
              }
            }));
  }
}
