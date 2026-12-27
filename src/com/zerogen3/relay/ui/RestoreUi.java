package com.zerogen3.relay.ui;

import static com.zerogen3.relay.ui.I18n.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.text.InputType;
import android.widget.EditText;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Backup;
import com.zerogen3.relay.service.BackupStore;
import com.zerogen3.relay.service.ExternalCopy;

/**
 * Restauration depuis l'appli Android (Réglages et assistant) : choix du fichier, mot de passe,
 * remplacement.
 */
public final class RestoreUi {
  static final int REQ_FILE = 71, REQ_DIR = 72, REQ_COPY = 73;

  interface Done {
    void restored(Backup.Snapshot s);
  }

  private RestoreUi() {}

  /**
   * Sélecteur de fichier Android : dossier de sauvegarde sur la carte SD, Téléchargements, Drive…
   */
  public static void pickFile(Activity a) {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*");
    try {
      a.startActivityForResult(i, REQ_FILE);
    } catch (Exception e) {
      note(a, t("Sélecteur de fichiers indisponible", "File picker unavailable"), Banner.ERR);
    }
  }

  /** Sélecteur de dossier Android, pour les sauvegardes automatiques. */
  public static void pickDir(Activity a) {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .addFlags(
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    try {
      a.startActivityForResult(i, REQ_DIR);
    } catch (Exception e) {
      note(a, t("Sélecteur de dossiers indisponible", "Folder picker unavailable"), Banner.ERR);
    }
  }

  /** Fichier de la copie externe, à créer dans un service en ligne (Google Drive…) (0.12.2). */
  public static void pickCopy(Activity a) {
    Intent i =
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_TITLE, "zero-gen3-relay.zgrb");
    try {
      a.startActivityForResult(i, REQ_COPY);
    } catch (Exception e) {
      note(a, t("Sélecteur de fichiers indisponible", "File picker unavailable"), Banner.ERR);
    }
  }

  /** Première copie tout de suite, résultat en bandeau. */
  private static void copyTo(final Activity a, Uri u) {
    try {
      ExternalCopy.choose(a, u);
    } catch (Exception e) {
      note(a, t("Fichier refusé : ", "File refused: ") + e.getMessage(), Banner.ERR);
      return;
    }
    note(a, t("Première copie en cours…", "First copy in progress…"), Banner.INFO);
    final Handler h = new Handler();
    new Thread(
            new Runnable() {
              @Override
              public void run() {
                final boolean ok = ExternalCopy.write(a, -1);
                h.post(
                    new Runnable() {
                      @Override
                      public void run() {
                        copied(a, ok);
                      }
                    });
              }
            })
        .start();
  }

  private static void copied(Activity a, boolean ok) {
    note(
        a,
        ok
            ? t(
                "Copie remise. Vérifiez une fois son arrivée depuis un autre appareil.",
                "Copy handed over. Check once from another device that it has arrived.")
            : t(
                "Copie en échec : détail dans le journal du relais.",
                "Copy failed: details in the relay log."),
        ok ? Banner.OK : Banner.ERR);
  }

  /** À appeler depuis onActivityResult. Renvoie vrai si le résultat concernait la sauvegarde. */
  static boolean onResult(final Activity a, int req, int res, Intent data, final Done done) {
    if (req != REQ_FILE && req != REQ_DIR && req != REQ_COPY) {
      return false;
    }
    if (res != Activity.RESULT_OK || data == null || data.getData() == null) {
      return true;
    }
    final Uri u = data.getData();
    if (req == REQ_COPY) {
      copyTo(a, u);
      return true;
    }
    if (req == REQ_DIR) {
      try {
        BackupStore.setDir(a, u);
        note(a, t("Dossier de sauvegarde choisi", "Backup folder selected"), Banner.OK);
        new Thread(
                new Runnable() {
                  public void run() {
                    BackupStore.saveNow(a);
                  }
                })
            .start();
      } catch (Exception e) {
        note(a, t("Dossier refusé : ", "Folder refused: ") + e.getMessage(), Banner.ERR);
      }
      return true;
    }
    askPassword(a, u, done);
    return true;
  }

  private static void askPassword(final Activity a, final Uri u, final Done done) {
    final EditText pw = new EditText(a);
    pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
    pw.setHint(t("Mot de passe de sauvegarde (10 caractères)", "Backup password (10 characters)"));
    new AlertDialog.Builder(a)
        .setTitle(t("Restaurer la sauvegarde", "Restore the backup"))
        .setMessage(
            t(
                "Le mot de passe est affiché sur le téléphone client dans Admin → Sauvegarde. La"
                    + " configuration"
                    + " actuelle de ce téléphone sera remplacée.",
                "The password is shown on the client phone in Admin → Backup. This phone's current"
                    + " configuration will be replaced."))
        .setView(pw)
        .setNegativeButton(t("Annuler", "Cancel"), null)
        .setPositiveButton(
            t("Restaurer", "Restore"),
            new DialogInterface.OnClickListener() {
              public void onClick(DialogInterface d, int w) {
                run(a, u, pw.getText().toString().trim(), done);
              }
            })
        .show();
  }

  private static void run(final Activity a, final Uri u, final String pw, final Done done) {
    final Handler h = new Handler();
    note(a, t("Restauration…", "Restoring…"), Banner.INFO);
    new Thread(
            new Runnable() {
              public void run() {
                String msg;
                Backup.Snapshot s = null;
                try {
                  byte[] file = BackupStore.readUri(a, u);
                  Backup.read(file, pw); // vérifie le mot de passe avant d'arrêter le relais
                  a.stopService(new Intent(a, RelayService.class));
                  Thread.sleep(1500);
                  s = BackupStore.restore(a, file, pw);
                  a.startService(new Intent(a, RelayService.class));
                  msg = t("Sauvegarde restaurée", "Backup restored");
                } catch (Backup.BadPassword e) {
                  msg = e.getMessage();
                } catch (Exception e) {
                  a.startService(new Intent(a, RelayService.class));
                  msg = t("Restauration impossible : ", "Restore failed: ") + e.getMessage();
                }
                final String fm = msg;
                final Backup.Snapshot fs = s;
                h.post(
                    new Runnable() {
                      public void run() {
                        Banner.show(a, fm, fs != null ? Banner.OK : Banner.ERR);
                        if (fs != null && done != null) {
                          done.restored(fs);
                        }
                      }
                    });
              }
            })
        .start();
  }

  private static void note(Activity a, String m, int tone) {
    Banner.show(a, m, tone);
  }
}
