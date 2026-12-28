package com.zerogen3.relay.ui.settings;

import android.app.Activity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.Ui;

/**
 * Rubrique repliable de l'écran Réglages (0.12.4) : icône, titre, résumé, puis ses cartes. Même
 * présentation que les Réglages de la page.
 */
final class Group {
  static final int ICON_DP = 22;

  final String id;
  private final LinearLayout head;
  private final LinearLayout body;
  private final TextView sum;
  private final TextView chev;
  private Card[] cards = {};

  Group(Activity a, LinearLayout col, String id, int icon, String title) {
    this.id = id;
    head = Ui.card(a, col);
    LinearLayout row = Ui.hbox(a);
    row.setMinimumHeight(Ui.dp(a, 32));
    row.addView(picture(a, icon));
    LinearLayout names = Ui.vbox(a);
    names.addView(Ui.text(a, title, 16, true, Ui.TXT));
    sum = Ui.text(a, "", 13, false, Ui.MUT);
    sum.setPadding(0, 0, 0, 0);
    names.addView(sum);
    row.addView(names, Card.half());
    chev = Ui.text(a, "", 16, false, Ui.MUT);
    row.addView(chev);
    head.addView(row);
    body = Ui.vbox(a);
    col.addView(body);
    show(false);
  }

  private static ImageView picture(Activity a, int icon) {
    ImageView pic = new ImageView(a);
    pic.setImageResource(icon);
    pic.setColorFilter(Ui.TXT);
    int side = Ui.dp(a, ICON_DP);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(side, side);
    p.setMargins(0, 0, Ui.dp(a, 12), 0);
    pic.setLayoutParams(p);
    return pic;
  }

  /** Colonne où poser les cartes. */
  LinearLayout body() {
    return body;
  }

  /** Cartes de la rubrique, déjà posées dans body(). */
  Group with(Card... content) {
    cards = content.clone();
    return this;
  }

  void onTap(View.OnClickListener l) {
    head.setOnClickListener(l);
  }

  /** Haut de la rubrique dans la colonne. */
  int top() {
    return head.getTop();
  }

  boolean open() {
    return body.getVisibility() == View.VISIBLE;
  }

  void show(boolean on) {
    body.setVisibility(on ? View.VISIBLE : View.GONE);
    chev.setText(on ? "▾" : "▸");
  }

  /** Vrai si une des cartes signale quelque chose à faire. */
  boolean alert() {
    for (Card c : cards) {
      if (c.alert()) {
        return true;
      }
    }
    return false;
  }

  /**
   * Cartes à jour, puis résumé : la première carte à traiter, sinon la première qui en donne un.
   */
  void update(RelayService s, Snapshot n) {
    for (Card c : cards) {
      c.update(s, n);
    }
    boolean warn = alert();
    String txt = "";
    for (Card c : cards) {
      if (txt.length() == 0 && c.alert() == warn) {
        txt = c.summary();
      }
    }
    sum.setText(txt);
    sum.setTextColor(warn ? Ui.WARN : Ui.MUT);
    sum.setVisibility(txt.length() == 0 ? View.GONE : View.VISIBLE);
  }
}
