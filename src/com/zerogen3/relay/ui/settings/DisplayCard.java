package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.widget.LinearLayout;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.Ui;
import java.util.ArrayList;
import java.util.List;

/**
 * Affichage en mode autonome : langue, thème, unités, taille. Piloté par un téléphone client, tout
 * se règle dans la page (0.12.4).
 */
final class DisplayCard extends Card {
  DisplayCard(final Activity a, LinearLayout col) {
    super(a, col);
    addTitle();
    choice(t("language"), languages(true), languages(false), I18n.lang(a), "lang");
    choice(
        t("theme"),
        new String[] {"Auto", t("light"), t("dark")},
        new String[] {I18n.AUTO, I18n.LIGHT, I18n.DARK},
        I18n.theme(a),
        "theme");
    choice(
        t("distance"),
        new String[] {"km, km/h", "miles, mph"},
        new String[] {I18n.KMH, I18n.MPH},
        I18n.unit(a),
        "unit");
    choice(
        t("temperature"),
        new String[] {"°C", "°F"},
        new String[] {I18n.CELSIUS, I18n.FAHRENHEIT},
        I18n.temp(a),
        "temp");
    choice(
        t("displaySizeBikeScreen"),
        new String[] {t("normal"), t("large"), t("extraLarge")},
        new String[] {"100", "115", "130"},
        I18n.size(a),
        "size");
  }

  /** « Auto », puis chaque langue fournie : son nom ou son code. */
  private static String[] languages(boolean names) {
    List<String> out = new ArrayList<String>();
    out.add(names ? t("auto") : I18n.AUTO);
    for (String l : Lang.known()) {
      out.add(names ? Lang.in(l, "langName") : l);
    }
    return out.toArray(new String[0]);
  }

  private void addTitle() {
    root.addView(
        Ui.withTip(activity, Ui.label(activity, t("display")), t("autoFollowsPhonesLanguage")));
  }

  private void choice(String title, String[] labels, String[] values, String current, String key) {
    root.addView(Ui.choice(activity, title, labels, values, current, setter(key)));
  }

  /** Enregistre un réglage d'affichage et redessine l'écran. */
  private Ui.Pick setter(final String key) {
    return new Ui.Pick() {
      @Override
      public void on(String v) {
        I18n.set(activity, key, v);
        RelayService s = service();
        if (s != null) {
          s.displayChanged();
        }
        activity.recreate();
      }
    };
  }
}
