package com.zerogen3.relay.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/**
 * Bandeau de retour des écrans Android (0.9.35), même règle que la page : un seul à la fois, en
 * haut ; info et réussite 4 s, avertissement et erreur jusqu'à ✕ ou l'action suivante.
 */
public final class Banner {
  /** Information. */
  public static final int INFO = 0;

  /** Réussite. */
  public static final int OK = 1;

  /** Avertissement. */
  public static final int WARN = 2;

  /** Erreur. */
  public static final int ERR = 3;

  static final long SHORT_MS = 4000;
  static final String TAG = "zgBanner";
  static final String[] ICONS = {"i", "✓", "!", "✕"};
  static final String[] FAILS = {
    "échec", "fichier refusé", "lecture impossible", "restauration impossible", "dossier refusé",
    "failed", "file refused", "cannot read", "restore failed", "folder refused"
  };

  private Banner() {}

  /** Ton d'un message texte : échec ou refus → erreur, sinon réussite. */
  public static int toneOf(String m) {
    String s = m == null ? "" : m.toLowerCase(Locale.ROOT);
    for (String f : FAILS) {
      if (s.startsWith(f)) {
        return ERR;
      }
    }
    return OK;
  }

  /** Affiche le bandeau (depuis n'importe quel fil), en remplaçant le précédent. */
  public static void show(final Activity a, final String text, final int tone) {
    a.runOnUiThread(
        new Runnable() {
          @Override
          public void run() {
            place(a, text, Math.max(INFO, Math.min(ERR, tone)));
          }
        });
  }

  /** Retire le bandeau de l'écran s'il y en a un. */
  public static void clear(Context c) {
    if (c instanceof Activity) {
      View v = ((Activity) c).getWindow().getDecorView().findViewWithTag(TAG);
      if (v != null && v.getParent() instanceof ViewGroup) {
        ((ViewGroup) v.getParent()).removeView(v);
      }
    }
  }

  private static void place(Activity a, String text, int tone) {
    clear(a);
    View root = a.findViewById(android.R.id.content);
    if (!(root instanceof ViewGroup) || a.isFinishing()) {
      return;
    }
    ViewGroup content = (ViewGroup) root;
    final LinearLayout b = row(a, text, tone);
    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
    lp.setMargins(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), 0);
    content.addView(b, lp);
    if (tone == INFO || tone == OK) {
      b.postDelayed(
          new Runnable() {
            @Override
            public void run() {
              if (b.getParent() instanceof ViewGroup) {
                ((ViewGroup) b.getParent()).removeView(b);
              }
            }
          },
          SHORT_MS);
    }
  }

  private static LinearLayout row(final Activity a, String text, int tone) {
    int[] k = Ui.bannerColors();
    int color = k[3 + tone];
    LinearLayout b = Ui.hbox(a);
    b.setTag(TAG);
    b.setGravity(Gravity.TOP);
    b.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10));
    b.setBackground(Ui.round(a, k[0], 14, color));
    b.setElevation(Ui.dp(a, 6));
    b.setClickable(true);
    TextView ico = Ui.text(a, ICONS[tone], 15, true, color);
    ico.setMinWidth(Ui.dp(a, 22));
    b.addView(ico);
    TextView t = Ui.text(a, text, 14, false, k[1]);
    b.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
    TextView x = Ui.text(a, "✕", 16, false, k[2]);
    x.setTypeface(Typeface.DEFAULT);
    x.setGravity(Gravity.CENTER);
    x.setMinWidth(Ui.dp(a, 40));
    x.setMinHeight(Ui.dp(a, 32));
    x.setContentDescription(I18n.t("Fermer", "Close"));
    x.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            clear(a);
          }
        });
    b.addView(x);
    return b;
  }
}
