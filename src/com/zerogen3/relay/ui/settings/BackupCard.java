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
    root.addView(Ui.withTip(a, Ui.label(a, t("backup")), tip()));
    sdTxt = part(t("sdCard"));
    sdPick = act(t("chooseFolder"), true, dir());
    sdChange = act(t("changeFolder"), false, dir());
    extTxt = part(t("externalCopy"));
    extHelp = text(driveHelp(), 13, false, Ui.MUT);
    extPick = act(t("chooseFile"), true, copy());
    root.addView(extHelp);
    extChange = act(t("changeFile"), false, copy());
    extStop =
        act(
            t("stopExternalCopy"),
            false,
            new View.OnClickListener() {
              @Override
              public void onClick(View v) {
                ExternalCopy.stop(activity);
                banner(t("externalCopyStoppedFile"), Banner.OK);
              }
            });
    part(t("restore")).setText(t("sdCardExternalCopy"));
    act(
        t("restoreMore"),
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
    return t("googleDriveAppMust");
  }

  private static String tip() {
    return t("sdCardEncryptedBackup");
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
    return bad ? t("check") : sdTxt.getText().toString();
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
      return t("noneOptionalSdCard");
    }
    long bad = ExternalCopy.badSince(activity);
    long at = ExternalCopy.at(activity);
    String name = ExternalCopy.name(activity) + " · ";
    if (bad > 0) {
      return name
          + (ExternalCopy.denied(activity) ? t("accessRefusedSince") : t("failingSince"))
          + Dates.day(bad)
          + (ExternalCopy.denied(activity) ? t("chooseFileAgain") : t("triedAgainAutomatically"));
    }
    return name + (at == 0 ? t("firstCopyProgressWord") : t("lastCopy") + Dates.dayTime(at));
  }

  private static String status(boolean bkDir, String bkErr, long bkAt) {
    if (!bkDir) {
      return t("noFolderChosenNo");
    }
    if (bkErr != null) {
      return t("lastBackupFailed") + bkErr;
    }
    if (bkAt == 0) {
      return t("folderChosenFirstBackup");
    }
    return t("lastBackup") + Dates.dayTime(bkAt);
  }
}
