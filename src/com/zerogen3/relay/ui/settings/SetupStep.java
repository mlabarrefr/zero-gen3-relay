package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.widget.TextView;

/** Une étape d'installation : vérification et action. */
abstract class SetupStep {
  final String title;
  final String help;
  TextView mark;
  TextView btn;

  SetupStep(String title, String help) {
    this.title = title;
    this.help = help;
  }

  /** Étape faite. */
  abstract boolean done();

  /** Ouvre le réglage qui la règle. */
  abstract void fix();

  /** Faite mais à reprendre (affichée en orange, comptée comme faite). */
  boolean warn() {
    return false;
  }

  /** Texte du bouton. */
  String action() {
    return t("Autoriser", "Allow");
  }
}
