package com.zerogen3.relay.service;

import android.content.Context;
import android.os.SystemClock;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.concurrent.ExecutorService;

/**
 * Arrêt automatique du guidage, en mode relais : contact coupé (plus d'alimentation USB) et partage
 * de connexion perdu depuis 15, 30, 45 ou 60 s.
 */
public final class AutoStop {
  /** Délais proposés (s). */
  public static final int[] CHOICES = {15, 30, 45, 60};

  static final int DEFAULT_SEC = 60;

  /** Clé du réglage. */
  private static final String KEY = "autoStopSec";

  private final Context context;
  private final BikeState st;
  private final ExecutorService net;
  private final Logger log;
  private final MapsBridge maps;
  private long lostSince;
  private volatile boolean stopping;

  /** Crée la surveillance. */
  public AutoStop(Context context, BikeState st, ExecutorService net, Logger log, MapsBridge maps) {
    this.context = context;
    this.st = st;
    this.net = net;
    this.log = log;
    this.maps = maps;
  }

  /** Délai réglé (s), 60 par défaut. */
  public int delaySec() {
    return delaySec(context);
  }

  private static int delaySec(Context context) {
    int v = Checks.prefs(context).getInt(KEY, DEFAULT_SEC);
    return offered(v) ? v : DEFAULT_SEC;
  }

  /** Délai choisi sur la page (0.12.4) ; une valeur non proposée est ignorée. */
  public static void setDelay(Context context, int sec, Logger log) {
    if (!offered(sec) || sec == delaySec(context)) {
      return;
    }
    Checks.prefs(context).edit().putInt(KEY, sec).apply();
    log.log(
        I18n.t("Arrêt automatique du guidage : délai ", "Automatic guidance stop: delay ")
            + sec
            + " s");
  }

  private static boolean offered(int sec) {
    for (int c : CHOICES) {
      if (c == sec) {
        return true;
      }
    }
    return false;
  }

  /** Appelé toutes les 5 s. */
  public void check(boolean guiding) {
    if (Checks.MODE_LOCAL.equals(Checks.mode(context))) {
      lostSince = 0;
      return;
    }
    boolean plugged;
    synchronized (st) {
      plugged = st.phonePlugged;
    }
    boolean wifi = Checks.firstIp().length() > 0;
    boolean mapsGuiding = guiding || MapsBridge.mapsGuiding();
    if (!mapsGuiding || plugged || wifi) {
      if (lostSince > 0 && mapsGuiding) {
        log.log(
            I18n.t("Arrêt automatique annulé : ", "Automatic stop cancelled: ")
                + (plugged
                    ? I18n.t("alimentation revenue", "power is back")
                    : I18n.t("partage de connexion revenu", "hotspot is back")));
      }
      lostSince = 0;
      return;
    }
    countDown(SystemClock.elapsedRealtime());
  }

  private void countDown(long now) {
    if (lostSince == 0) {
      lostSince = now;
      log.log(
          I18n.t(
                  "Contact coupé et partage de connexion perdu : arrêt du guidage dans ",
                  "Ignition off and hotspot lost: guidance stops in ")
              + delaySec()
              + I18n.t(" s si rien ne revient", " s if nothing comes back"));
      return;
    }
    if (now - lostSince >= delaySec() * 1000L && !stopping) {
      stopping = true;
      lostSince = 0;
      log.log(
          I18n.t(
                  "Arrêt automatique du guidage : plus d'alimentation ni de partage de connexion"
                      + " depuis ",
                  "Guidance stopped automatically: no power and no hotspot for ")
              + delaySec()
              + " s");
      net.execute(
          new Runnable() {
            @Override
            public void run() {
              try {
                maps.stop();
              } finally {
                stopping = false;
              }
            }
          });
    }
  }
}
