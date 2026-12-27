package com.zerogen3.relay.service;

import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.ui.Bilingual;
import com.zerogen3.relay.ui.I18n;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Mise à jour de l'appli depuis la page (0.11.3) : fichier APK reçu au fil de l'eau, contrôlé (même
 * paquet, même signature, version supérieure), puis installé par le système ; Android demande
 * toujours une confirmation à l'écran du relais.
 */
public final class AppUpdate {
  /** Sans réponse d'Android après la demande de confirmation : échec affiché (0.11.8). */
  static final long CONFIRM_MS = 3 * 60_000L;

  /** Taille maximale d'un APK accepté (octets). */
  static final long MAX_APK = 64L << 20;

  /** Étapes visibles depuis la page. */
  public static final String IDLE = "idle";

  /** Contrôles réussis : confirmation attendue sur le relais. */
  public static final String CONFIRM = "confirm";

  /** Refus avant installation (conditions, fichier, contrôles). */
  public static final String REFUSED = "refused";

  /** Échec ou refus signalé par le système. */
  public static final String FAILED = "failed";

  private final File apk;
  private volatile String phase = IDLE;
  private volatile Bilingual message = Bilingual.NONE;
  private volatile String toVersion = "";
  private volatile long confirmAt;

  /** Fichier reçu gardé dans le cache de l'appli, effacé après un refus ou un échec. */
  public AppUpdate(File cacheDir) {
    this.apk = new File(cacheDir, "update.apk");
  }

  private static RelayService svc() {
    return RelayService.instance;
  }

  /** Raison du refus avant tout envoi, ou null si la mise à jour est possible. */
  public String refusal() {
    BikeState st = svc().state();
    if (st.connected && st.ready) {
      return I18n.t(
          "Moto prête à rouler : coupez le contact ou attendez la fin du trajet",
          "Bike ready to ride: turn the ignition off or wait for the end of the trip");
    }
    if (st.navActive) {
      return I18n.t("Indisponible pendant un guidage", "Unavailable during guidance");
    }
    if (svc().perf().on()) {
      return I18n.t(
          "Indisponible pendant une mesure de performance",
          "Unavailable during a performance measurement");
    }
    return null;
  }

  /** Reçoit, contrôle et lance l'installation ; message d'erreur, ou null si tout est prêt. */
  public String receive(InputStream in, long len) {
    String no = refusal();
    if (no == null && (len <= 0 || len > MAX_APK)) {
      no = I18n.t("taille de fichier non valable", "invalid file size");
    }
    if (no == null) {
      no = store(in, len);
    }
    if (no == null) {
      no = check();
    }
    if (no == null) {
      no = install();
    }
    if (no != null) {
      end(REFUSED, no, no);
      if (!apk.delete()) {
        svc()
            .log(
                I18n.t(
                    "Mise à jour : fichier temporaire non effacé",
                    "Update: temporary file not deleted"));
      }
    }
    return no;
  }

  private String store(InputStream in, long len) {
    long got;
    try (OutputStream o = new BufferedOutputStream(new FileOutputStream(apk))) {
      got = Http.copy(in, o, len, len, NO_TRANSFER);
    } catch (IOException e) {
      return I18n.t("fichier incomplet : ", "incomplete file: ") + e.getMessage();
    }
    return got == len
        ? null
        : I18n.t("fichier incomplet : ", "incomplete file: ")
            + got
            + " / "
            + len
            + I18n.t(" octets", " bytes");
  }

  /** Même paquet, même signature, version supérieure. */
  @SuppressWarnings("deprecation")
  private String check() {
    PackageManager pm = svc().getPackageManager();
    PackageInfo next = pm.getPackageArchiveInfo(apk.getPath(), PackageManager.GET_SIGNATURES);
    PackageInfo cur;
    try {
      cur = pm.getPackageInfo(svc().getPackageName(), PackageManager.GET_SIGNATURES);
    } catch (PackageManager.NameNotFoundException e) {
      return I18n.t("version installée illisible", "installed version unreadable");
    }
    if (next == null) {
      return I18n.t("fichier APK illisible", "unreadable APK file");
    }
    toVersion = next.versionName == null ? "" : next.versionName;
    if (!svc().getPackageName().equals(next.packageName)) {
      return I18n.t("autre appli (", "another app (") + next.packageName + ")";
    }
    if (next.signatures == null || !Arrays.equals(next.signatures, cur.signatures)) {
      return I18n.t(
          "signature différente de la version installée",
          "signature differs from the installed version");
    }
    if (next.versionCode <= cur.versionCode) {
      return "version "
          + toVersion
          + I18n.t(" pas plus récente que ", " not newer than ")
          + cur.versionName;
    }
    return null;
  }

  /** Session d'installation : le système renvoie l'écran de confirmation à UpdateReceiver. */
  private String install() {
    PackageInstaller pi = svc().getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams p =
        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    p.setAppPackageName(svc().getPackageName());
    try {
      int id = pi.createSession(p);
      try (PackageInstaller.Session s = pi.openSession(id)) {
        copyInto(s);
        Intent back = new Intent(svc(), UpdateReceiver.class);
        s.commit(
            PendingIntent.getBroadcast(svc(), id, back, PendingIntent.FLAG_UPDATE_CURRENT)
                .getIntentSender());
      }
    } catch (IOException | SecurityException e) {
      return I18n.t("installation impossible : ", "installation failed: ") + e.getMessage();
    }
    end(CONFIRM, "Confirmez sur l'écran du relais", "Confirm on the relay's screen");
    confirmAt = System.currentTimeMillis();
    svc()
        .log(
            I18n.t("Mise à jour : ", "Update: ")
                + toVersion
                + I18n.t(
                    " contrôlée, confirmation demandée sur le relais",
                    " checked, confirmation requested on the relay"));
    return null;
  }

  private void copyInto(PackageInstaller.Session s) throws IOException {
    try (InputStream in = new FileInputStream(apk);
        OutputStream o = s.openWrite("relay.apk", 0, apk.length())) {
      byte[] b = new byte[65536];
      for (int n = in.read(b); n > 0; n = in.read(b)) {
        o.write(b, 0, n);
      }
      s.fsync(o);
    }
  }

  /** Résultat du système (UpdateReceiver) : échec ou refus à l'écran. */
  public void systemSays(int status, String why) {
    if (status == PackageInstaller.STATUS_SUCCESS) {
      return; // le relais est remplacé, puis relancé par BootReceiver
    }
    if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
      end(FAILED, "Mise à jour refusée sur le relais", "Update refused on the relay");
    } else {
      end(
          FAILED,
          "Échec de l'installation" + (why == null ? "" : " : " + why),
          "Installation failed" + (why == null ? "" : ": " + why));
    }
    svc().log(I18n.t("Mise à jour : ", "Update: ") + message.own());
    if (!apk.delete()) {
      svc()
          .log(
              I18n.t(
                  "Mise à jour : fichier temporaire non effacé",
                  "Update: temporary file not deleted"));
    }
  }

  private void end(String ph, String fr, String english) {
    message = new Bilingual(fr, english);
    phase = ph;
  }

  /** Confirmation sans réponse d'Android depuis CONFIRM_MS : échec, nouvel envoi possible. */
  private void expire() {
    if (CONFIRM.equals(phase) && System.currentTimeMillis() - confirmAt > CONFIRM_MS) {
      end(
          FAILED,
          "Pas de réponse d'Android sur le relais : renvoyez le fichier",
          "No answer from Android on the relay: send the file again");
      svc()
          .log(
              I18n.t(
                  "Mise à jour : pas de réponse d'Android en 3 min, demande abandonnée",
                  "Update: no answer from Android within 3 min, request dropped"));
    }
  }

  /** État pour la page. */
  public String json() {
    expire();
    Bilingual no =
        Bilingual.of(
            new Bilingual.Text() {
              @Override
              public String get() {
                return refusal();
              }
            });
    try {
      return new org.json.JSONObject() // échappement JSON commun (0.11.10)
          .put("phase", phase)
          .put("msg", message.fr)
          .put("msgEn", message.en)
          .put("to", toVersion)
          .put("version", RelayService.VERSION)
          .put("refusal", no.fr == null ? org.json.JSONObject.NULL : no.fr)
          .put("refusalEn", no.en == null ? org.json.JSONObject.NULL : no.en)
          .toString();
    } catch (org.json.JSONException e) {
      return "{}";
    }
  }

  /** Sans suivi : la page affiche sa propre progression. */
  private static final Http.Transfer NO_TRANSFER =
      new Http.Transfer() {
        @Override
        public void at(long done, long total) {
          // rien : progression suivie par la page
        }

        @Override
        public boolean cancelled() {
          return false;
        }
      };
}
