package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Petite boîte à outils d'écran (même style que la page client), thème clair ou sombre. */
public final class Ui {
  private Ui() {}

  // Couleurs du thème courant (fixées par apply())
  public static int BG, CARD, LINE, TXT, MUT, OK, WARN, ERR;

  /** Fond des boutons principaux (vert clair dans les deux thèmes) et texte posé dessus. */
  static final int ACC = Color.rgb(155, 229, 100),
      ON_ACC = Color.rgb(14, 17, 19),
      PILL = Color.rgb(255, 181, 71);

  static boolean dark = true;

  static {
    palette(true);
  }

  private static void palette(boolean d) {
    dark = d;
    if (d) {
      BG = Color.rgb(14, 17, 19);
      CARD = Color.rgb(22, 27, 31);
      LINE = Color.rgb(42, 50, 56);
      TXT = Color.rgb(232, 236, 239);
      MUT = Color.rgb(154, 163, 171);
      OK = Color.rgb(155, 229, 100);
      WARN = Color.rgb(255, 181, 71);
      ERR = Color.rgb(255, 107, 107);
    } else {
      BG = Color.rgb(243, 245, 246);
      CARD = Color.WHITE;
      LINE = Color.rgb(213, 219, 224);
      TXT = Color.rgb(20, 25, 28);
      MUT = Color.rgb(91, 102, 112);
      OK = Color.rgb(47, 122, 18);
      WARN = Color.rgb(184, 110, 0);
      ERR = Color.rgb(198, 40, 40);
    }
  }

  /** À appeler au début de chaque écran : langue, unités et thème selon les réglages. */
  static void apply(Activity a) {
    I18n.load(a);
    palette(I18n.dark(a));
    if (Build.VERSION.SDK_INT >= 21) {
      a.getWindow().setStatusBarColor(BG);
    }
    if (Build.VERSION.SDK_INT >= 23) {
      a.getWindow()
          .getDecorView()
          .setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
    }
  }

  public static int dp(Context c, int v) {
    return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
  }

  public static LinearLayout vbox(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  public static LinearLayout hbox(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  public static TextView text(Context c, String s, int sp, boolean bold, int color) {
    TextView t = new TextView(c);
    t.setText(s);
    t.setTextSize(sp);
    t.setTextColor(color);
    if (bold) {
      t.setTypeface(Typeface.DEFAULT_BOLD);
    }
    t.setPadding(0, dp(c, 4), 0, dp(c, 4));
    return t;
  }

  static GradientDrawable round(Context c, int fill, int radiusDp, int stroke) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(dp(c, Math.min(radiusDp, 200)));
    if (stroke != 0) {
      g.setStroke(dp(c, 1), stroke);
    }
    return g;
  }

  public static LinearLayout card(Context c, LinearLayout parent) {
    LinearLayout k = vbox(c);
    k.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 14));
    k.setBackground(round(c, CARD, 16, dark ? 0 : Color.rgb(227, 232, 236)));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, dp(c, 12), 0, 0);
    parent.addView(k, lp);
    return k;
  }

  public static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
    TextView b = text(c, s, 15, true, primary ? ON_ACC : TXT);
    b.setGravity(Gravity.CENTER);
    b.setMinHeight(dp(c, 48));
    b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
    b.setBackground(primary ? round(c, ACC, 14, 0) : round(c, Color.TRANSPARENT, 14, LINE));
    b.setOnClickListener(l);
    b.setClickable(true);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, dp(c, 8), 0, 0);
    b.setLayoutParams(lp);
    return b;
  }

  public static TextView pill(Context c, String s, View.OnClickListener l) {
    TextView b = text(c, s, 13, true, ON_ACC);
    b.setGravity(Gravity.CENTER);
    b.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
    b.setBackground(round(c, PILL, 999, 0));
    b.setOnClickListener(l);
    return b;
  }

  public static TextView label(Context c, String s) {
    TextView t = text(c, s, 12, true, MUT);
    t.setLetterSpacing(0.08f);
    return t;
  }

  /** Choix segmenté (ex. Auto / Clair / Sombre) ; l'option active est surlignée. */
  public static LinearLayout segmented(
      final Context c, String[] labels, final String[] values, String current, final Pick pick) {
    LinearLayout row = hbox(c);
    for (int i = 0; i < labels.length; i++) {
      final String v = values[i];
      boolean on = v.equals(current);
      TextView b = text(c, labels[i], 14, true, on ? ON_ACC : TXT);
      b.setGravity(Gravity.CENTER);
      b.setMinHeight(dp(c, 44));
      b.setBackground(on ? round(c, ACC, 12, 0) : round(c, Color.TRANSPARENT, 12, LINE));
      b.setOnClickListener(
          new View.OnClickListener() {
            public void onClick(View x) {
              pick.on(v);
            }
          });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
      if (i < labels.length - 1) {
        lp.setMargins(0, 0, dp(c, 6), 0);
      }
      row.addView(b, lp);
    }
    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
    rp.setMargins(0, dp(c, 4), 0, dp(c, 8));
    row.setLayoutParams(rp);
    return row;
  }

  public interface Pick {
    void on(String value);
  }
}
