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
    linkTxt = text(t("starting"), 18, true, Ui.TXT);
    r1.addView(linkTxt, half());
    socTxt = text("", 30, true, Ui.TXT);
    r1.addView(socTxt);
    root.addView(r1);
    subTxt = text("", 13, false, Ui.MUT);
    root.addView(subTxt);
  }

  /** Service pas encore démarré. */
  void starting() {
    linkTxt.setText(t("startingRelay"));
  }

  @Override
  void update(RelayService s, Snapshot n) {
    dot.setTextColor(color(n));
    linkTxt.setText(linkText(n));
    socTxt.setText(n.soc >= 0 && n.connected ? n.soc + " %" : "");
    subTxt.setText(
        t("relayColon")
            + modeLabel(n.mode)
            + (n.phoneBatt >= 0 ? t("phoneDot") + n.phoneBatt + " %" : ""));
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
      return t("bikeStoppedRespondingSwitch");
    }
    if (n.connected) {
      return t("bikeConnected");
    }
    return n.released ? t("bikeReleased") : I18n.link(n.link);
  }

  private static String modeLabel(String m) {
    if ("FULL".equals(m)) {
      return t("fullPowerIgnition");
    }
    if ("ECO".equals(m)) {
      return t("ecoIgnitionOff");
    }
    if ("SLEEP".equals(m)) {
      return t("standby");
    }
    if ("OFF".equals(m)) {
      return t("stoppedLowBattery");
    }
    return m == null || m.length() == 0 ? "–" : m;
  }
}
