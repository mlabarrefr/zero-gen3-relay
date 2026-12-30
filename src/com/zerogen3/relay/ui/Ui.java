package com.zerogen3.relay.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Arrays;

/** Petite boîte à outils d'écran (même style que la page client), thème clair ou sombre. */
public final class Ui {
  private Ui() {}

  // Couleurs du thème courant (fixées par apply())
  public static int BG, CARD, LINE, TXT, MUT, OK, WARN, ERR;

  /** Fond des boutons principaux (vert clair dans les deux thèmes) et texte posé dessus. */
  static final int ACC = Color.rgb(155, 229, 100),
      ON_ACC = Color.rgb(14, 17, 19),
      PILL = Color.rgb(255, 181, 71);

  /** Largeur commune des listes de choix (dp). */
  private static final int CHOICE_DP = 148;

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
    a.getWindow().setStatusBarColor(BG);
    a.getWindow()
        .getDecorView()
        .setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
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
    b.setOnClickListener(acting(l));
    b.setClickable(true);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, dp(c, 8), 0, 0);
    b.setLayoutParams(lp);
    return b;
  }

  /** Couleurs du bandeau de retour : fond, texte, discret, puis info, réussite, alerte, erreur. */
  static int[] bannerColors() {
    return new int[] {CARD, TXT, MUT, MUT, OK, WARN, ERR};
  }

  /** Action suivante : le bandeau de retour affiché est retiré avant l'action (0.9.35). */
  static View.OnClickListener acting(final View.OnClickListener l) {
    if (l == null) {
      return null;
    }
    return new View.OnClickListener() {
      @Override
      public void onClick(View v) {
        Banner.clear(v.getContext());
        l.onClick(v);
      }
    };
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

  /**
   * Réglage à choix multiple (0.11.13, même aspect que la page) : libellé à gauche, choix actuel à
   * droite ; un appui ouvre la liste.
   */
  public static LinearLayout choice(
      final Context c,
      final String title,
      final String[] labels,
      final String[] values,
      String current,
      final Pick pick) {
    final int at = Math.max(0, Arrays.asList(values).indexOf(current));
    LinearLayout row = hbox(c);
    row.addView(text(c, title, 14, true, TXT), new LinearLayout.LayoutParams(0, -2, 1));
    TextView box = text(c, labels[at] + "  ▾", 14, false, TXT);
    box.setGravity(Gravity.CENTER_VERTICAL);
    box.setPadding(dp(c, 12), 0, dp(c, 12), 0);
    box.setMinHeight(dp(c, 44));
    box.setBackground(round(c, BG, 12, LINE));
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(c, CHOICE_DP), -2);
    bp.setMargins(dp(c, 8), 0, 0, 0);
    row.addView(box, bp);
    row.setMinimumHeight(dp(c, 60));
    row.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View x) {
            Banner.clear(c);
            openChoice(c, title, labels, values, at, pick);
          }
        });
    return row;
  }

  /** Boîte de dialogue au thème de l'appli, clair ou sombre. */
  public static AlertDialog.Builder dialog(Context c) {
    int theme =
        dark
            ? android.R.style.Theme_Material_Dialog_Alert
            : android.R.style.Theme_Material_Light_Dialog_Alert;
    return new AlertDialog.Builder(c, theme);
  }

  /** Liste des choix : un appui choisit et referme. */
  private static void openChoice(
      Context c, String title, String[] labels, final String[] values, int at, final Pick pick) {
    dialog(c)
        .setTitle(title)
        .setSingleChoiceItems(
            labels,
            at,
            new DialogInterface.OnClickListener() {
              @Override
              public void onClick(DialogInterface d, int i) {
                d.dismiss();
                pick.on(values[i]);
              }
            })
        .setNegativeButton(I18n.t("Annuler", "Cancel"), null)
        .show();
  }

  /**
   * Interrupteur (0.9.35, même aspect que la page) : libellé à gauche, interrupteur à droite ; un
   * appui sur la rangée bascule et appelle pick avec "1" ou "0".
   */
  public static LinearLayout toggle(final Context c, String label, boolean on, final Pick pick) {
    final LinearLayout row = hbox(c);
    row.addView(text(c, label, 14, true, TXT), new LinearLayout.LayoutParams(0, -2, 1));
    final FrameLayout sw = new FrameLayout(c);
    final View knob = new View(c);
    knob.setBackground(round(c, Color.WHITE, 999, 0));
    sw.addView(knob, new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20)));
    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(c, 44), dp(c, 26));
    sp.setMargins(dp(c, 12), 0, 0, 0);
    row.addView(sw, sp);
    row.setMinimumHeight(dp(c, 48));
    row.setClickable(true);
    row.setTag(on);
    paintSwitch(c, sw, knob, on);
    row.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            Banner.clear(c);
            boolean now = !Boolean.TRUE.equals(row.getTag());
            row.setTag(now);
            paintSwitch(c, sw, knob, now);
            pick.on(now ? "1" : "0");
          }
        });
    return row;
  }

  private static void paintSwitch(Context c, FrameLayout sw, View knob, boolean on) {
    sw.setBackground(round(c, on ? OK : LINE, 13, 0));
    FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20));
    kp.gravity = Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START);
    kp.setMargins(dp(c, 3), 0, dp(c, 3), 0);
    knob.setLayoutParams(kp);
  }

  /**
   * Titre avec bouton rond « i » (0.9.35, même règle que la page) : le texte long est dans une
   * bulle qui s'ouvre et se ferme d'un appui.
   */
  public static LinearLayout withTip(Context c, View head, String tip) {
    LinearLayout row = hbox(c);
    row.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
    final TextView bubble = text(c, tip, 13, false, MUT);
    bubble.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));
    bubble.setBackground(round(c, LINE, 10, 0));
    bubble.setVisibility(View.GONE);
    TextView ib = text(c, "i", 12, true, MUT);
    ib.setGravity(Gravity.CENTER);
    ib.setPadding(0, 0, 0, 0);
    ib.setBackground(round(c, Color.TRANSPARENT, 999, LINE));
    ib.setContentDescription("Info");
    ib.setOnClickListener(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            bubble.setVisibility(bubble.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
          }
        });
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22));
    ip.setMargins(dp(c, 8), 0, 0, 0);
    row.addView(ib, ip);
    final LinearLayout box = vbox(c);
    box.addView(row);
    box.addView(bubble);
    return box;
  }

  public interface Pick {
    void on(String value);
  }
}
