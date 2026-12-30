package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.service.BackupStore;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.service.ExternalCopy;
import com.zerogen3.relay.ui.Banner;
import com.zerogen3.relay.ui.RestoreUi;
import com.zerogen3.relay.ui.Ui;

/** Sauvegarde : carte SD, copie externe (0.12.2), restauration. */
final class BackupCard extends Card {
  static final int OLD_DAYS = 7;

  private final TextView sdTxt;
  private final TextView sdPick;
  private final TextView sdChange;
  private final TextView extTxt;
  private final TextView extHelp;
  private final TextView extPick;
  private final TextView extChange;
  private final TextView extStop;
  private boolean bad;

  BackupCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.withTip(a, Ui.label(a, t("SAUVEGARDE", "BACKUP")), tip()));
    sdTxt = part(t("Carte SD", "SD card"));
    sdPick = act(t("Choisir le dossier…", "Choose folder…"), true, dir());
    sdChange = act(t("Changer de dossier…", "Change folder…"), false, dir());
    extTxt = part(t("Copie externe", "External copy"));
    extHelp = text(driveHelp(), 13, false, Ui.MUT);
    extPick = act(t("Choisir un fichier…", "Choose a file…"), true, copy());
    root.addView(extHelp);
    extChange = act(t("Changer de fichier…", "Change file…"), false, copy());
    extStop =
        act(
            t("Arrêter la copie externe", "Stop the external copy"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                ExternalCopy.stop(activity);
                banner(
                    t(
                        "Copie externe arrêtée. Le fichier déjà envoyé n'est pas effacé.",
                        "External copy stopped. The file already sent is not deleted."),
                    Banner.OK);
              }
            });
    part(t("Restaurer", "Restore"))
        .setText(
            t("Depuis la carte SD ou la copie externe", "From the SD card or the external copy"));
    act(
        t("Restaurer…", "Restore…"),
        false,
        new View.OnClickListener() {
          @Override
          public void onClick(View v) {
            RestoreUi.pickFile(activity);
          }
        });
  }

  /** Rappel sous « Choisir un fichier… » (0.12.6). */
  private static String driveHelp() {
    return t(
        "Google Drive : l'appli doit être installée, activée et connectée à un compte sur ce"
            + " relais.",
        "Google Drive: the app must be installed, turned on and signed in to an account on this"
            + " relay.");
  }

  private static String tip() {
    return t(
        "Carte SD : sauvegarde chiffrée après chaque charge ou trajet et une fois par jour (5"
            + " gardées), conservée si l'appli est désinstallée. Copie externe : un seul fichier"
            + " chiffré, réécrit une fois par jour au plus dans le service choisi (Google Drive…),"
            + " qui l'envoie ensuite sur internet. Mot de passe : sur le téléphone client,"
            + " Réglages → Sauvegarde ; à garder ailleurs que sur ce relais.",
        "SD card: encrypted backup after each charge or trip and once a day (5 kept), kept if the"
            + " app is uninstalled. External copy: a single encrypted file, rewritten once a day at"
            + " most in the chosen service (Google Drive…), which then sends it over the internet."
            + " Password: on the client phone, Settings → Backup; keep it somewhere other than on"
            + " this relay.");
  }

  /** Partie de la carte : titre, puis ligne d'état. */
  private TextView part(String title) {
    TextView h = text(title, 15, true, Ui.TXT);
    h.setPadding(0, dp(14), 0, 0);
    root.addView(h);
    TextView s = text("", 13, false, Ui.MUT);
    root.addView(s);
    return s;
  }

  private TextView act(String label, boolean primary, View.OnClickListener l) {
    TextView b = Ui.button(activity, label, primary, l);
    root.addView(b);
    return b;
  }

  private View.OnClickListener dir() {
    return new View.OnClickListener() {
      @Override
      public void onClick(View v) {
        RestoreUi.pickDir(activity);
      }
    };
  }

  private View.OnClickListener copy() {
    return new View.OnClickListener() {
      @Override
      public void onClick(View v) {
        RestoreUi.pickCopy(activity);
      }
    };
  }

  @Override
  String summary() {
    return bad ? t("À vérifier", "To check") : sdTxt.getText().toString();
  }

  @Override
  boolean alert() {
    return bad;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    SharedPreferences bp = Checks.prefs(activity);
    long bkAt = bp.getLong(BackupStore.K_AT, 0);
    String bkErr = bp.getString(BackupStore.K_ERR, null);
    boolean bkDir = BackupStore.dir(activity) != null;
    sdTxt.setText(status(bkDir, bkErr, bkAt));
    boolean old = System.currentTimeMillis() - bkAt > OLD_DAYS * BackupStore.DAY;
    boolean sdBad = !bkDir || bkErr != null || old;
    sdTxt.setTextColor(sdBad ? Ui.ERR : Ui.MUT);
    show(sdPick, !bkDir);
    show(sdChange, bkDir);
    boolean on = ExternalCopy.on(activity);
    boolean extBad = ExternalCopy.badSince(activity) > 0;
    bad = sdBad || extBad;
    extTxt.setText(external(on));
    extTxt.setTextColor(extBad ? Ui.ERR : Ui.MUT);
    boolean pick = !on || ExternalCopy.denied(activity);
    show(extPick, pick);
    show(extHelp, pick);
    show(extChange, !pick);
    show(extStop, on);
  }

  private static void show(View v, boolean on) {
    v.setVisibility(on ? View.VISIBLE : View.GONE);
  }

  private String external(boolean on) {
    if (!on) {
      return t(
          "Aucune (facultatif). La carte SD part avec le relais en cas de vol.",
          "None (optional). The SD card goes with the relay if it is stolen.");
    }
    long bad = ExternalCopy.badSince(activity);
    long at = ExternalCopy.at(activity);
    String name = ExternalCopy.name(activity) + " · ";
    if (bad > 0) {
      return name
          + (ExternalCopy.denied(activity)
              ? t("accès refusé depuis le ", "access refused since ")
              : t("en échec depuis le ", "failing since "))
          + Dates.day(bad)
          + (ExternalCopy.denied(activity)
              ? t(". Choisir de nouveau le fichier.", ". Choose the file again.")
              : t(". Nouvel essai automatique.", ". Tried again automatically."));
    }
    return name
        + (at == 0
            ? t("première copie en cours", "first copy in progress")
            : t("dernière copie : ", "last copy: ") + Dates.dayTime(at));
  }

  private static String status(boolean bkDir, String bkErr, long bkAt) {
    if (!bkDir) {
      return t(
          "Aucun dossier choisi : pas de sauvegarde automatique",
          "No folder chosen: no automatic backup");
    }
    if (bkErr != null) {
      return t("Dernière sauvegarde en échec : ", "Last backup failed: ") + bkErr;
    }
    if (bkAt == 0) {
      return t(
          "Dossier choisi, première sauvegarde en cours",
          "Folder chosen, first backup in progress");
    }
    return t("Dernière sauvegarde : ", "Last backup: ") + Dates.dayTime(bkAt);
  }
}
