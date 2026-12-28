package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import com.zerogen3.relay.R;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;
import com.zerogen3.relay.ui.MotoActivity;
import com.zerogen3.relay.ui.SimActivity;
import com.zerogen3.relay.ui.Ui;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Vue de l'écran Réglages : en-tête, état, guidage en cours, puis rubriques repliables. Une seule
 * est ouverte à la fois, comme dans la page (0.12.4).
 */
public final class SettingsScreen {
  /** Rubrique ouverte, gardée dans l'intention de l'écran. */
  private static final String OPEN = "settingsGroup";

  /** Rubriques qui s'ouvrent d'elles-mêmes tant qu'il reste quelque chose à y faire. */
  private static final List<String> FIRST = Arrays.asList("setup", "access");

  private final Activity activity;
  private final boolean local;
  private final boolean iphone;
  private final ScrollView view;
  private final StatusCard status;
  private final NavCard nav;
  private final List<Group> groups = new ArrayList<Group>();
  private final boolean english = I18n.en;
  private boolean ready;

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
    status = new StatusCard(activity, col);
    nav = new NavCard(activity, col);
    groups(col);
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
    col.addView(modeButton());
  }

  /** Écran moto (mode autonome) ou simulateur. */
  private View modeButton() {
    final Class<?> screen = local ? MotoActivity.class : SimActivity.class;
    return Ui.button(
        activity,
        local ? t("Écran moto", "Bike screen") : t("Simulateur", "Simulator"),
        true,
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            activity.startActivity(new Intent(activity, screen));
            if (local) {
              activity.finish();
            }
          }
        });
  }

  /** Rubriques (0.12.4) : sur un relais, seulement ce qui ne se règle pas dans la page. */
  private void groups(LinearLayout col) {
    if (local) {
      Group g = add(col, "display", R.drawable.ic_set_display, t("Affichage", "Display"));
      g.with(new DisplayCard(activity, g.body()));
    } else {
      Group g =
          add(
              col,
              "access",
              R.drawable.ic_set_access,
              t("Accès et téléphone associé", "Access and paired phone"));
      Card access = new AccessCard(activity, g.body(), iphone);
      g.with(new PairCard(activity, g.body()), access, new CertCard(activity, g.body()));
    }
    Group setup = add(col, "setup", R.drawable.ic_set_setup, t("Installation", "Setup"));
    setup.with(new SetupCard(activity, setup.body(), local, iphone));
    if (local) {
      Group g = add(col, "danger", R.drawable.ic_set_danger, t("Zones de danger", "Danger zones"));
      g.with(new RadarsCard(activity, g.body()));
    }
    Group backup = add(col, "backup", R.drawable.ic_set_backup, t("Sauvegarde", "Backup"));
    backup.with(new BackupCard(activity, backup.body()));
    device(
        add(
            col,
            "device",
            R.drawable.ic_set_bike,
            t("Ce téléphone et la moto", "This phone and the bike")));
    Group log = add(col, "log", R.drawable.ic_set_log, t("Journal du relais", "Relay log"));
    log.with(new LogCard(activity, log.body()));
  }

  private void device(Group g) {
    Card dim = new DimCard(activity, g.body());
    if (local) {
      g.with(dim, new LinkCard(activity, g.body()), new BikeCard(activity, g.body()));
    } else {
      g.with(dim, new BikeCard(activity, g.body()));
    }
  }

  private Group add(LinearLayout col, final String id, int icon, String title) {
    final Group g = new Group(activity, col, id, icon, title);
    g.onTap(
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            open(g.open() ? "" : id);
            view.post(
                new Runnable() {
                  @Override
                  public void run() {
                    view.smoothScrollTo(0, g.top());
                  }
                });
          }
        });
    groups.add(g);
    return g;
  }

  /** Une seule rubrique ouverte ; le choix est gardé si l'écran est redessiné (recreate). */
  private void open(String id) {
    activity.getIntent().putExtra(OPEN, id);
    for (Group g : groups) {
      g.show(g.id.equals(id));
    }
  }

  /**
   * Première lecture : la rubrique déjà ouverte, sinon l'installation ou l'accès s'il y a quelque
   * chose à y faire.
   */
  private void openFirst() {
    String id = activity.getIntent().getStringExtra(OPEN);
    for (Group g : groups) {
      if (id == null && g.alert() && FIRST.contains(g.id)) {
        id = g.id;
      }
    }
    open(id == null ? "" : id);
  }

  /** Vrai si la langue a changé depuis la construction (choix du téléphone associé, 0.12.4). */
  public boolean outdated() {
    return english != I18n.en;
  }

  /** Mise à jour de toutes les cartes ; false si le service n'est pas encore démarré. */
  public boolean refresh() {
    RelayService s = RelayService.instance;
    if (s == null) {
      status.starting();
      return false;
    }
    Snapshot snap = Snapshot.read(s.state(), s.energy().modeText());
    status.update(s, snap);
    nav.update(s, snap);
    for (Group g : groups) {
      g.update(s, snap);
    }
    if (!ready) {
      ready = true;
      openFirst();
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
