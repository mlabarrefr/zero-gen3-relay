package com.zerogen3.relay.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Simulateur du tableau de bord (relais seulement) : montre ce que le relais envoie, ou enverrait,
 * à la moto pendant un guidage — même sans moto connectée. Actualisé toutes les 500 ms.
 */
public class SimActivity extends Activity {
  static final String[] MAN_FR = {
    "Indéfini",
    "Tout droit",
    "Demi-tour à droite",
    "Demi-tour à gauche",
    "Voie de droite",
    "Légèrement à droite",
    "À droite",
    "Fortement à droite",
    "Voie du milieu",
    "Voie de gauche",
    "Légèrement à gauche",
    "À gauche",
    "Fortement à gauche",
    "Entrée autoroute à droite",
    "Entrée autoroute à gauche",
    "Sortie autoroute à droite",
    "Sortie autoroute à gauche",
    "Autoroute : rester à droite",
    "Autoroute : rester à gauche"
  };
  static final String[] MAN_EN = {
    "Undefined",
    "Straight on",
    "U-turn right",
    "U-turn left",
    "Right lane",
    "Slight right",
    "Turn right",
    "Sharp right",
    "Middle lane",
    "Left lane",
    "Slight left",
    "Turn left",
    "Sharp left",
    "Motorway entrance right",
    "Motorway entrance left",
    "Motorway exit right",
    "Motorway exit left",
    "Motorway: keep right",
    "Motorway: keep left"
  };
  static final String[] GLYPH = {
    "•", "↑", "↷", "↶", "↗", "↗", "↱", "↘", "↑", "↖", "↖", "↰", "↙", "↗", "↖", "↘", "↙", "↗", "↖"
  };

  private final Handler h = new Handler();
  private TextView status, arrow, dist, man, lines, foot;
  private LinearLayout screen;

  static String manName(int m) {
    boolean en = I18n.en;
    if (m >= 0 && m < MAN_FR.length) {
      return en ? MAN_EN[m] : MAN_FR[m];
    }
    if (m >= 19 && m <= 30) {
      return (en ? "Roundabout, exit " : "Rond-point, sortie ") + (m - 18);
    }
    if (m >= 31 && m <= 42) {
      return (en ? "Roundabout (left), exit " : "Rond-point (gauche), sortie ") + (m - 30);
    }
    if (m == 43) {
      return en ? "Depart" : "Départ";
    }
    if (m == 44) {
      return en ? "Arrive" : "Arrivée";
    }
    return (en ? "Manoeuvre " : "Manœuvre ") + m;
  }

  static String glyph(int m) {
    if (m >= 0 && m < GLYPH.length) {
      return GLYPH[m];
    }
    if (m >= 19 && m <= 30) {
      return "⟳" + (m - 18);
    }
    if (m >= 31 && m <= 42) {
      return "⟲" + (m - 30);
    }
    if (m == 44) {
      return "◉";
    }
    return "•";
  }

  static String distTxt(int m) {
    if (I18n.mph) {
      double mi = m / 1609.344;
      return mi >= 0.2
          ? String.format(Locale.ROOT, "%.1f mi", mi)
          : Math.round(m * 3.28084 / 10) * 10 + " ft";
    }
    return m >= 1000 ? String.format(Locale.FRANCE, "%.1f km", m / 1000.0) : m + " m";
  }

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    requestWindowFeature(Window.FEATURE_NO_TITLE);
    Ui.apply(this);
    ScrollView sv = new ScrollView(this);
    sv.setBackgroundColor(Ui.BG);
    LinearLayout col = Ui.vbox(this);
    col.setPadding(dp(16), dp(20), dp(16), dp(24));
    sv.addView(col);

    LinearLayout head = Ui.hbox(this);
    head.addView(
        Ui.text(
            this, I18n.t("Simulateur du tableau de bord", "Dashboard simulator"), 20, true, Ui.TXT),
        new LinearLayout.LayoutParams(0, -2, 1));
    head.addView(
        Ui.pill(
            this,
            I18n.t("Fermer", "Close"),
            new View.OnClickListener() {
              public void onClick(View v) {
                finish();
              }
            }));
    col.addView(head);
    col.addView(
        Ui.text(
            this,
            I18n.t(
                "Ce que le relais envoie (ou enverrait) à la moto pendant un guidage. Lancer un"
                    + " guidage depuis le téléphone client pour le voir ici, même sans moto"
                    + " connectée.",
                "What the relay sends (or would send) to the bike during guidance. Start guidance"
                    + " from the client phone to see it here, even without the bike connected."),
            13,
            false,
            Ui.MUT));

    status = Ui.text(this, "", 14, true, Ui.WARN);
    status.setPadding(0, dp(12), 0, dp(8));
    col.addView(status);

    // l'« écran » de la moto : fond sombre, quel que soit le thème
    screen = Ui.vbox(this);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(0xFF0B0D0F);
    bg.setCornerRadius(dp(18));
    bg.setStroke(dp(2), 0xFF2A3036);
    screen.setBackground(bg);
    screen.setPadding(dp(18), dp(16), dp(18), dp(16));
    LinearLayout top = Ui.hbox(this);
    arrow = Ui.text(this, "", 56, true, 0xFF9BE564);
    arrow.setMinWidth(dp(80));
    arrow.setGravity(Gravity.CENTER);
    top.addView(arrow);
    LinearLayout tcol = Ui.vbox(this);
    tcol.setPadding(dp(12), 0, 0, 0);
    dist = Ui.text(this, "", 34, true, 0xFFFFFFFF);
    man = Ui.text(this, "", 14, false, 0xFFAAB4BD);
    tcol.addView(dist);
    tcol.addView(man);
    top.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1));
    screen.addView(top);
    lines = Ui.text(this, "", 18, false, 0xFFFFFFFF);
    lines.setTypeface(Typeface.MONOSPACE);
    lines.setPadding(0, dp(14), 0, dp(10));
    lines.setLineSpacing(0, 1.15f);
    screen.addView(lines);
    foot = Ui.text(this, "", 15, false, 0xFFAAB4BD);
    screen.addView(foot);
    col.addView(screen);

    col.addView(
        Ui.text(
            this,
            I18n.t(
                "Les lignes de texte sont reproduites telles qu'envoyées (19 caractères par ligne)."
                    + " L'aspect réel du tableau de bord peut différer.",
                "Text lines are shown as sent (19 characters per line). The real dashboard may look"
                    + " different."),
            12,
            false,
            Ui.MUT));
    setContentView(sv);
  }

  private final Runnable tick =
      new Runnable() {
        public void run() {
          refresh();
          h.postDelayed(this, 500);
        }
      };

  @Override
  protected void onResume() {
    super.onResume();
    if (AppLock.guard(this)) {
      return;
    }
    h.post(tick);
  }

  @Override
  protected void onPause() {
    super.onPause();
    h.removeCallbacks(tick);
  }

  private void refresh() {
    RelayService s = RelayService.instance;
    if (s == null) {
      status.setText(I18n.t("Relais arrêté", "Relay stopped"));
      screen.setVisibility(View.GONE);
      return;
    }
    BikeState st = s.state();
    String text;
    int mn, d, dest;
    long eta, sentAt;
    boolean sent, active;
    synchronized (st) {
      active = st.navActive;
      text = st.prevText;
      mn = st.prevManeuver;
      d = st.prevDistM;
      dest = st.prevDestM;
      eta = st.prevEta;
      sent = st.prevSent;
      sentAt = st.navLastSent;
    }
    if (!active || text == null) {
      status.setText(I18n.t("Aucun guidage en cours", "No guidance in progress"));
      status.setTextColor(Ui.MUT);
      screen.setVisibility(View.GONE);
      return;
    }
    screen.setVisibility(View.VISIBLE);
    SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.FRANCE),
        hms = new SimpleDateFormat("HH:mm:ss", Locale.FRANCE);
    if (sent) {
      status.setText(
          I18n.t("Envoyé à la moto à ", "Sent to the bike at ") + hms.format(new Date(sentAt)));
      status.setTextColor(Ui.OK);
    } else {
      status.setText(
          I18n.t(
              "Aperçu : moto non connectée (rien n'est envoyé)",
              "Preview: bike not connected (nothing is sent)"));
      status.setTextColor(Ui.WARN);
    }
    arrow.setText(glyph(mn));
    dist.setText(distTxt(d));
    man.setText(manName(mn));
    lines.setText(text.length() == 0 ? "—" : text);
    foot.setText(
        (dest > 0 ? I18n.t("Reste ", "Remaining ") + distTxt(dest) : "")
            + (eta > 0
                ? (dest > 0 ? " · " : "")
                    + I18n.t("Arrivée ", "Arrival ")
                    + hm.format(new Date(eta))
                : ""));
  }

  private int dp(int v) {
    return Ui.dp(this, v);
  }
}
