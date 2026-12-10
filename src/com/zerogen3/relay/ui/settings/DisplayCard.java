package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.widget.LinearLayout;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.Ui;

/** Affichage de ce téléphone : langue, thème, unités, taille, luminosité. */
final class DisplayCard extends Card {
  DisplayCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("AFFICHAGE", "DISPLAY")));
    choice(
        t("Langue", "Language"),
        new String[] {"Auto", "Français", "English"},
        new String[] {I18n.AUTO, I18n.FR, I18n.EN},
        I18n.lang(a),
        "lang");
    choice(
        t("Thème", "Theme"),
        new String[] {"Auto", t("Clair", "Light"), t("Sombre", "Dark")},
        new String[] {I18n.AUTO, I18n.LIGHT, I18n.DARK},
        I18n.theme(a),
        "theme");
    choice(
        t("Unités", "Units"),
        new String[] {"km/h", "mph"},
        new String[] {I18n.KMH, I18n.MPH},
        I18n.unit(a),
        "unit");
    choice(
        t("Taille d'affichage (écran moto)", "Display size (bike screen)"),
        new String[] {"85 %", "100 %", "115 %"},
        new String[] {"85", "100", "115"},
        I18n.size(a),
        "size");
    root.addView(
        Ui.segmented(
            a,
            new String[] {"130 %", "150 %", "175 %"},
            new String[] {"130", "150", "175"},
            I18n.size(a),
            setter("size")));
    dim();
    addNote();
  }

  private void addNote() {
    root.addView(
        text(
            t(
                "« Auto » suit la langue et le thème du téléphone. La langue et l'unité choisies"
                    + " ici s'appliquent aussi au texte affiché sur le tableau de bord de la moto.",
                "“Auto” follows the phone's language and theme. The language and unit chosen here"
                    + " also apply to the text shown on the bike's dashboard."),
            12,
            false,
            Ui.MUT));
  }

  private void choice(String title, String[] labels, String[] values, String current, String key) {
    root.addView(text(title, 14, true, Ui.TXT));
    root.addView(Ui.segmented(activity, labels, values, current, setter(key)));
  }

  private void dim() {
    root.addView(
        text(
            t(
                "Luminosité minimale (économise la batterie, limite la chaleur)",
                "Minimum brightness (saves battery, less heat)"),
            14,
            true,
            Ui.TXT));
    root.addView(
        Ui.segmented(
            activity,
            new String[] {t("Oui", "Yes"), t("Non", "No")},
            new String[] {"1", "0"},
            Checks.dimWanted(activity) ? "1" : "0",
            new Ui.Pick() {
              @Override
              public void on(String v) {
                Checks.setDim(activity, "1".equals(v));
                RelayService s = service();
                if (s != null) {
                  s.applyBrightness();
                }
                activity.recreate();
              }
            }));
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
