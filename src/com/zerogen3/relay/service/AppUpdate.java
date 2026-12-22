package com.zerogen3.relay.service;

import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Mise à jour de l'appli depuis la page (0.11.3) : fichier APK reçu au fil de l'eau, contrôlé
 * (même paquet, même signature, version supérieure), puis installé par le système ; Android
 * demande toujours une confirmation à l'écran du relais.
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
  private volatile String message = "";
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
      return "Moto prête à rouler : coupez le contact ou attendez la fin du trajet";
    }
    if (st.navActive) {
      return "Indisponible pendant un guidage";
    }
    if (svc().perf().on()) {
      return "Indisponible pendant une mesure de performance";
    }
    return null;
  }

  /** Reçoit, contrôle et lance l'installation ; message d'erreur, ou null si tout est prêt. */
  public String receive(InputStream in, long len) {
    String no = refusal();
    if (no == null && (len <= 0 || len > MAX_APK)) {
      no = "taille de fichier non valable";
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
      end(REFUSED, no);
      if (!apk.delete()) {
        svc().log("Mise à jour : fichier temporaire non effacé");
      }
    }
    return no;
  }

  private String store(InputStream in, long len) {
    long got;
    try (OutputStream o = new BufferedOutputStream(new FileOutputStream(apk))) {
      got = Http.copy(in, o, len, len, NO_TRANSFER);
    } catch (IOException e) {
      return "fichier incomplet : " + e.getMessage();
    }
    return got == len ? null : "fichier incomplet : " + got + " / " + len + " octets";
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
      return "version installée illisible";
    }
    if (next == null) {
      return "fichier APK illisible";
    }
    toVersion = next.versionName == null ? "" : next.versionName;
    if (!svc().getPackageName().equals(next.packageName)) {
      return "autre appli (" + next.packageName + ")";
    }
    if (next.signatures == null || !Arrays.equals(next.signatures, cur.signatures)) {
      return "signature différente de la version installée";
    }
    if (next.versionCode <= cur.versionCode) {
      return "version " + toVersion + " pas plus récente que " + cur.versionName;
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
      return "installation impossible : " + e.getMessage();
    }
    end(CONFIRM, "Confirmez sur l'écran du relais");
    confirmAt = System.currentTimeMillis();
    svc().log("Mise à jour : " + toVersion + " contrôlée, confirmation demandée sur le relais");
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
    String txt =
        status == PackageInstaller.STATUS_FAILURE_ABORTED
            ? "Mise à jour refusée sur le relais"
            : "Échec de l'installation" + (why == null ? "" : " : " + why);
    end(FAILED, txt);
    svc().log("Mise à jour : " + txt);
    if (!apk.delete()) {
      svc().log("Mise à jour : fichier temporaire non effacé");
    }
  }

  private void end(String ph, String msg) {
    phase = ph;
    message = msg;
  }

  /** Confirmation sans réponse d'Android depuis CONFIRM_MS : échec, nouvel envoi possible. */
  private void expire() {
    if (CONFIRM.equals(phase) && System.currentTimeMillis() - confirmAt > CONFIRM_MS) {
      end(FAILED, "Pas de réponse d'Android sur le relais : renvoyez le fichier");
      svc().log("Mise à jour : pas de réponse d'Android en 3 min, demande abandonnée");
    }
  }

  /** État pour la page. */
  public String json() {
    expire();
    String no = refusal();
    try {
      return new org.json.JSONObject() // échappement JSON commun (0.11.10)
          .put("phase", phase)
          .put("msg", message)
          .put("to", toVersion)
          .put("version", RelayService.VERSION)
          .put("refusal", no == null ? org.json.JSONObject.NULL : no)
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
