package com.zerogen3.relay.service;

import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.model.Translated;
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
  private volatile Translated message = Translated.NONE;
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
      return I18n.t("bikeReadyRideTurn");
    }
    if (st.navActive) {
      return I18n.t("unavailableDuringGuidance");
    }
    if (svc().perf().on()) {
      return I18n.t("unavailableDuringPerformanceMeasurement");
    }
    return null;
  }

  /** Reçoit, contrôle et lance l'installation ; message d'erreur, ou null si tout est prêt. */
  public String receive(InputStream in, long len) {
    String no = refusal();
    if (no == null && (len <= 0 || len > MAX_APK)) {
      no = I18n.t("invalidFileSize");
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
      end(REFUSED, Translated.same(no));
      if (!apk.delete()) {
        svc().log(I18n.t("updateTemporaryFileNot"));
      }
    }
    return no;
  }

  private String store(InputStream in, long len) {
    long got;
    try (OutputStream o = new BufferedOutputStream(new FileOutputStream(apk))) {
      got = Http.copy(in, o, len, len, NO_TRANSFER);
    } catch (IOException e) {
      return I18n.t("incompleteFile") + e.getMessage();
    }
    return got == len ? null : I18n.t("incompleteFile") + got + " / " + len + I18n.t("bytes");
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
      return I18n.t("installedVersionUnreadable");
    }
    if (next == null) {
      return I18n.t("unreadableApkFile");
    }
    toVersion = next.versionName == null ? "" : next.versionName;
    if (!svc().getPackageName().equals(next.packageName)) {
      return I18n.t("anotherApp") + next.packageName + ")";
    }
    if (next.signatures == null || !Arrays.equals(next.signatures, cur.signatures)) {
      return I18n.t("signatureDiffersInstalledVersion");
    }
    if (next.versionCode <= cur.versionCode) {
      return "version " + toVersion + I18n.t("notNewerThan") + cur.versionName;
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
      return I18n.t("installationFailed") + e.getMessage();
    }
    end(CONFIRM, Translated.key("confirmRelaysScreen"));
    confirmAt = System.currentTimeMillis();
    svc().log(I18n.t("update") + toVersion + I18n.t("checkedConfirmationRequestedRelay"));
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
      end(FAILED, Translated.key("updateRefusedRelay"));
    } else {
      end(
          FAILED,
          why == null
              ? Translated.key("installationFailedLabel")
              : Translated.key("installationFailed2", why));
    }
    svc().log(I18n.t("update") + message.own());
    if (!apk.delete()) {
      svc().log(I18n.t("updateTemporaryFileNot"));
    }
  }

  private void end(String ph, Translated text) {
    message = text;
    phase = ph;
  }

  /** Confirmation sans réponse d'Android depuis CONFIRM_MS : échec, nouvel envoi possible. */
  private void expire() {
    if (CONFIRM.equals(phase) && System.currentTimeMillis() - confirmAt > CONFIRM_MS) {
      end(FAILED, Translated.key("noAnswerAndroidRelay"));
      svc().log(I18n.t("updateNoAnswerAndroid"));
    }
  }

  /** État pour la page. */
  public String json() {
    expire();
    Translated no =
        Translated.of(
            new Translated.Text() {
              @Override
              public String get() {
                return refusal();
              }
            });
    try {
      org.json.JSONObject o = new org.json.JSONObject(); // échappement JSON commun (0.11.10)
      o.put("phase", phase).put("to", toVersion).put("version", RelayService.VERSION);
      for (String l : Lang.known()) {
        String r = no.in(l);
        o.put(Translated.field("msg", l), message.in(l));
        o.put(Translated.field("refusal", l), r == null ? org.json.JSONObject.NULL : r);
      }
      return o.toString();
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
