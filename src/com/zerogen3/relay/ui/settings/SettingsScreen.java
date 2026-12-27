package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.MotoActivity;
import com.zerogen3.relay.ui.SimActivity;
import com.zerogen3.relay.ui.Ui;
import com.zerogen3.relay.ui.WizardActivity;

/**
 * Vue de l'écran Réglages : en-tête et cartes (état, accès, association, certificat, arrêt
 * automatique, guidage, affichage, installation, zones de danger, sauvegarde, moto, journal).
 */
public final class SettingsScreen {
  private final Activity activity;
  private final boolean local;
  private final boolean iphone;
  private final ScrollView view;
  private StatusCard status;
  private Card[] cards;

  /** Construit l'écran ; local : relais sur ce téléphone ; iphone : client iPhone. */
  public SettingsScreen(Activity activity, boolean local, boolean iphone) {
    this.activity = activity;
    this.local = local;
    this.iphone = iphone;
    view = new ScrollView(activity);
    view.setBackgroundColor(Ui.BG);
    LinearLayout col = Ui.vbox(activity);
    col.setPadding(dp(16), dp(20), dp(16), dp(24));
    view.addView(col);
    header(col);
    cards(col);
  }

  /** Vue à afficher. */
  public View view() {
    return view;
  }

  private int dp(int v) {
    return Ui.dp(activity, v);
  }

  private void header(LinearLayout col) {
    LinearLayout head = Ui.hbox(activity);
    head.addView(Ui.text(activity, "Zero Gen3 Relay", 22, true, Ui.TXT), Card.half());
    head.addView(Ui.text(activity, "v" + RelayService.VERSION, 13, false, Ui.MUT));
    col.addView(head);
    String client = iphone ? "iPhone" : "Android";
    String mode =
        local
            ? t(
                "Mode : sur ce téléphone. Réglages, autorisations et journal.",
                "Mode: on this phone. Settings, permissions and log.")
            : t("Mode : relais pour ", "Mode: relay for ")
                + client
                + t(
                    ". Le relais tourne en arrière-plan : cet écran sert à l'installation et au"
                        + " dépannage.",
                    ". The relay runs in the background: this screen is for setup and"
                        + " troubleshooting.");
    col.addView(Ui.text(activity, mode, 13, false, Ui.MUT));
    col.addView(modeRow());
  }

  private LinearLayout modeRow() {
    LinearLayout row = Ui.hbox(activity);
    LinearLayout.LayoutParams left = Card.half();
    left.setMargins(0, 0, dp(8), 0);
    if (local) {
      row.addView(
          Ui.button(activity, t("Écran moto", "Bike screen"), true, go(MotoActivity.class, true)),
          left);
    } else {
      row.addView(
          Ui.button(activity, t("Simulateur", "Simulator"), true, go(SimActivity.class, false)),
          left);
    }
    row.addView(
        Ui.button(
            activity,
            t("Relancer l'assistant", "Run setup again"),
            false,
            go(WizardActivity.class, true)),
        Card.half());
    return row;
  }

  private View.OnClickListener go(final Class<?> screen, final boolean finish) {
    return new View.OnClickListener() {
      @Override
      public void onClick(View v) {
        activity.startActivity(new Intent(activity, screen));
        if (finish) {
          activity.finish();
        }
      }
    };
  }

  private void cards(LinearLayout col) {
    status = new StatusCard(activity, col);
    cards =
        new Card[] {
          status,
          new AccessCard(activity, col, local, iphone),
          new PairCard(activity, col, local),
          new CertCard(activity, col, local),
          new AutoStopCard(activity, col, local),
          new NavCard(activity, col),
          new DisplayCard(activity, col),
          new SetupCard(activity, col, local, iphone),
          new RadarsCard(activity, col, local),
          new BackupCard(activity, col),
          new BikeCard(activity, col),
          new LogCard(activity, col)
        };
  }

  /** Mise à jour de toutes les cartes ; false si le service n'est pas encore démarré. */
  public boolean refresh() {
    RelayService s = RelayService.instance;
    if (s == null) {
      status.starting();
      return false;
    }
    Snapshot snap = Snapshot.read(s.state(), s.energy().modeText());
    for (Card c : cards) {
      c.update(s, snap);
    }
    return true;
  }

  /** Résultat du sélecteur de fichiers radars ; true s'il a été traité. */
  public boolean onRadarsFile(int req, int res, Intent data) {
    if (req != RadarsCard.REQ_RADARS) {
      return false;
    }
    if (res == Activity.RESULT_OK && data != null && data.getData() != null) {
      RadarsCard.importFile(activity, data.getData());
    }
    return true;
  }
}
