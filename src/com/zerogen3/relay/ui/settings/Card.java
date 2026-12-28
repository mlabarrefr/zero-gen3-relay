package com.zerogen3.relay.ui.settings;

import android.app.Activity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.Ui;

/** Carte de l'écran Réglages : construite une fois, mise à jour toutes les 2 s. */
abstract class Card {
  protected final Activity activity;
  protected final LinearLayout root;

  /** Carte ajoutée à la colonne col. */
  Card(Activity activity, LinearLayout col) {
    this.activity = activity;
    this.root = Ui.card(activity, col);
  }

  /** Mise à jour d'après le service (jamais null) et l'état lu. */
  void update(RelayService s, Snapshot snap) {
    // carte statique par défaut
  }

  /** Résumé sous le titre de la rubrique (0.12.4) ; vide : rien. */
  String summary() {
    return "";
  }

  /** Vrai : résumé en orange, quelque chose est à faire. */
  boolean alert() {
    return false;
  }

  final TextView text(String s, int sp, boolean bold, int color) {
    return Ui.text(activity, s, sp, bold, color);
  }

  final int dp(int v) {
    return Ui.dp(activity, v);
  }

  /** Bandeau de retour en haut de l'écran (Banner.INFO, OK, WARN ou ERR). */
  final void banner(String m, int tone) {
    Banner.show(activity, m, tone);
  }

  /** Largeur partagée, marge à droite (bouton de gauche d'une rangée). */
  final LinearLayout.LayoutParams leftHalf() {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
    p.setMargins(0, 0, dp(8), 0);
    return p;
  }

  /** Largeur partagée, sans marge. */
  static LinearLayout.LayoutParams half() {
    return new LinearLayout.LayoutParams(0, -2, 1);
  }

  /** Service du relais, null s'il est arrêté. */
  static RelayService service() {
    return RelayService.instance;
  }

  /** Journalise si le service tourne. */
  static void log(String line) {
    RelayService s = RelayService.instance;
    if (s != null) {
      s.log(line);
    }
  }
}
