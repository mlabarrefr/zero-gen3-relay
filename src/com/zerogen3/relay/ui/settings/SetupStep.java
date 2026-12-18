package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.widget.TextView;

/** Une étape d'installation : vérification et action. */
abstract class SetupStep {
  final String title;
  final String help;
  TextView mark;
  TextView btn;
  TextView sub;

  SetupStep(String title, String help) {
    this.title = title;
    this.help = help;
  }

  /** Étape faite. */
  abstract boolean done();

  /** Ouvre le réglage qui la règle. */
  abstract void fix();

  /** Facultative : ni comptée dans le total, ni signalée comme manquante (0.11.7). */
  boolean optional() {
    return false;
  }

  /** Faite mais à reprendre (affichée en orange, comptée comme faite). */
  boolean warn() {
    return false;
  }

  /** Texte sous le titre (par défaut l'aide fixe ; l'étape Capteurs y met son avancement). */
  String detail() {
    return help;
  }

  /** Texte du bouton. */
  String action() {
    return t("Autoriser", "Allow");
  }
}
