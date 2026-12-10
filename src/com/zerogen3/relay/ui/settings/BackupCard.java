package com.zerogen3.relay.ui.settings;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.service.BackupStore;
import com.zerogen3.relay.service.Checks;
import com.zerogen3.relay.ui.RestoreUi;
import com.zerogen3.relay.ui.Ui;
import java.text.DateFormat;
import java.util.Date;

/** Sauvegarde sur la carte SD : dossier, dernière sauvegarde, restauration. */
final class BackupCard extends Card {
  static final int OLD_DAYS = 7;

  private final TextView bkTxt;

  BackupCard(final Activity a, LinearLayout col) {
    super(a, col);
    root.addView(Ui.label(a, t("SAUVEGARDE", "BACKUP")));
    bkTxt = text("", 13, false, Ui.MUT);
    root.addView(bkTxt);
    root.addView(buttons());
    root.addView(
        text(
            t(
                "Choisis un dossier sur la carte SD : il est gardé si l'appli est désinstallée."
                    + " Sauvegarde chiffrée après chaque charge ou trajet et une fois par jour (5"
                    + " gardées). Mot de passe : sur l'iPhone, Admin → Sauvegarde.",
                "Choose a folder on the SD card: it is kept if the app is uninstalled. Encrypted"
                    + " backup after each charge or trip and once a day (5 kept). Password: on the"
                    + " iPhone, Admin → Backup."),
            12,
            false,
            Ui.MUT));
  }

  private LinearLayout buttons() {
    LinearLayout row = Ui.hbox(activity);
    row.addView(
        Ui.button(
            activity,
            t("Choisir le dossier", "Choose folder"),
            true,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                RestoreUi.pickDir(activity);
              }
            }),
        leftHalf());
    row.addView(
        Ui.button(
            activity,
            t("Restaurer…", "Restore…"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                RestoreUi.pickFile(activity);
              }
            }),
        half());
    return row;
  }

  @Override
  void update(RelayService s, Snapshot n) {
    SharedPreferences bp = Checks.prefs(activity);
    long bkAt = bp.getLong(BackupStore.K_AT, 0);
    String bkErr = bp.getString(BackupStore.K_ERR, null);
    boolean bkDir = BackupStore.dir(activity) != null;
    bkTxt.setText(status(bkDir, bkErr, bkAt));
    boolean old = System.currentTimeMillis() - bkAt > OLD_DAYS * BackupStore.DAY;
    bkTxt.setTextColor(!bkDir || bkErr != null || old ? Ui.ERR : Ui.MUT);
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
    return t("Dernière sauvegarde : ", "Last backup: ")
        + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(bkAt));
  }
}
