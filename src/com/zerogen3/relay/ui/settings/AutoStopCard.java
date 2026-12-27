package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.widget.LinearLayout;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.Ui;

/** Délai d'arrêt automatique du guidage (mode relais). */
final class AutoStopCard extends Card {
  AutoStopCard(final Activity a, LinearLayout col, boolean local) {
    super(a, col);
    hideIf(local);
    root.addView(
        Ui.withTip(
            a,
            Ui.label(a, t("ARRÊT AUTOMATIQUE DU GUIDAGE", "AUTOMATIC GUIDANCE STOP")),
            t(
                "Si le relais n'est plus alimenté (contact coupé) et n'est plus connecté au partage"
                    + " du téléphone client, le guidage Google Maps est arrêté après le délai"
                    + " choisi.",
                "If the relay is no longer powered (ignition off) and no longer connected to the"
                    + " client phone hotspot, Google Maps guidance is stopped after the chosen"
                    + " delay.")));
    root.addView(
        Ui.choice(
            a,
            t("Délai", "Delay"),
            new String[] {"15 s", "30 s", "45 s", "60 s"},
            new String[] {"15", "30", "45", "60"},
            String.valueOf(Checks.prefs(a).getInt("autoStopSec", 60)),
            new Ui.Pick() {
              @Override
              public void on(String v) {
                Checks.prefs(a).edit().putInt("autoStopSec", Integer.parseInt(v)).apply();
                log(
                    I18n.t(
                            "Arrêt automatique du guidage : délai ",
                            "Automatic guidance stop: delay ")
                        + v
                        + " s");
                a.recreate();
              }
            }));
  }
}
