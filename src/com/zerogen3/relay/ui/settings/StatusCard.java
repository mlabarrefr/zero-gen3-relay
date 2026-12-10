package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.Ui;

/** État de la moto : liaison, batterie, mode d'énergie du relais. */
final class StatusCard extends Card {
  private final TextView dot;
  private final TextView linkTxt;
  private final TextView socTxt;
  private final TextView subTxt;

  StatusCard(Activity a, LinearLayout col) {
    super(a, col);
    LinearLayout r1 = Ui.hbox(a);
    dot = text("●", 18, false, Ui.MUT);
    dot.setPadding(0, 0, dp(8), 0);
    r1.addView(dot);
    linkTxt = text(t("Démarrage…", "Starting…"), 18, true, Ui.TXT);
    r1.addView(linkTxt, half());
    socTxt = text("", 30, true, Ui.TXT);
    r1.addView(socTxt);
    root.addView(r1);
    subTxt = text("", 13, false, Ui.MUT);
    root.addView(subTxt);
  }

  /** Service pas encore démarré. */
  void starting() {
    linkTxt.setText(t("Démarrage du relais…", "Starting the relay…"));
  }

  @Override
  void update(RelayService s, Snapshot n) {
    dot.setTextColor(color(n));
    linkTxt.setText(linkText(n));
    socTxt.setText(n.soc >= 0 && n.connected ? n.soc + " %" : "");
    subTxt.setText(
        t("Relais : ", "Relay: ")
            + modeLabel(n.mode)
            + (n.phoneBatt >= 0 ? t(" · téléphone ", " · phone ") + n.phoneBatt + " %" : ""));
  }

  private static int color(Snapshot n) {
    if (n.stuck) {
      return Ui.ERR;
    }
    if (n.connected) {
      return Ui.OK;
    }
    return n.released ? Ui.WARN : Ui.ERR;
  }

  private static String linkText(Snapshot n) {
    if (n.stuck) {
      return t(
          "La moto ne répond plus : couper puis remettre le contact",
          "The bike stopped responding: switch the ignition off and on");
    }
    if (n.connected) {
      return t("Moto connectée", "Bike connected");
    }
    return n.released ? t("Moto libérée", "Bike released") : I18n.link(n.link);
  }

  private static String modeLabel(String m) {
    if ("FULL".equals(m)) {
      return t("plein régime (contact mis)", "full power (ignition on)");
    }
    if ("ECO".equals(m)) {
      return t("éco (contact coupé)", "eco (ignition off)");
    }
    if ("SLEEP".equals(m)) {
      return t("veille", "standby");
    }
    if ("OFF".equals(m)) {
      return t("arrêt (batterie faible)", "stopped (low battery)");
    }
    return m == null || m.length() == 0 ? "–" : m;
  }
}
