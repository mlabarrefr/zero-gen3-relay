package com.zerogen3.relay.service;

import static com.zerogen3.relay.ui.I18n.t;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.PerfJson;
import com.zerogen3.relay.model.PerfRun;
import com.zerogen3.relay.model.PerfText;
import com.zerogen3.relay.ui.I18n;
import java.util.Calendar;
import java.util.List;

/**
 * Mesure de performance (0.11.0), départ arrêté : accéléromètre au rythme le plus rapide et GPS
 * seul sur un fil à part, calcul par PerfRun, textes sur le tableau de bord comme le guidage
 * (distances à 0, heure d'arrivée 00:00), essais notés dans le journal. Refusée pendant un
 * guidage ; arrêtée si un guidage démarre.
 */
public final class PerfMode {
  static final long TICK_MS = 250;
  static final double GPS_MAX_S = 2.0;

  private final HandlerThread thread = new HandlerThread("performance");
  private final Handler handler;
  private final SensorManager sm;
  private final LocationManager lm;
  private PerfRun run;
  private String shown = "";
  private long sentAt;
  private int saved;
  private boolean mph;
  private boolean en;
  private String type = "";

  /** Mesure du relais : capteurs du téléphone, fil de calcul à part. */
  public PerfMode(Context c) {
    sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
    lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
    thread.start();
    handler = new Handler(thread.getLooper());
  }

  private static RelayService svc() {
    return RelayService.instance;
  }

  /** Mesure en cours (calibrage compris, jusqu'à la fin de l'affichage final). */
  public synchronized boolean on() {
    return run != null;
  }

  /**
   * Lance une mesure : type de test ("dep"), nombre d'essais (0 : durée) ou durée en minutes.
   * Renvoie un message de refus, ou null si elle démarre.
   */
  public synchronized String start(String test, int runs, int minutes) {
    String no = refusal(test);
    if (no != null) {
      return no;
    }
    Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    if (acc == null || lm == null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
      return t("GPS ou accéléromètre indisponible", "GPS or accelerometer unavailable");
    }
    mph = I18n.mph;
    en = I18n.en;
    type = test;
    run = new PerfRun(PerfText.thresholds(mph), runs, minutes * 60000000000L);
    saved = 0;
    shown = "";
    if (!listen(acc)) {
      stopNow();
      return t("Localisation non autorisée", "Location not allowed");
    }
    run.start(SystemClock.elapsedRealtimeNanos());
    handler.post(tick);
    svc().log(PerfText.startLine(runs, minutes, en));
    return null;
  }

  /** Raison d'un refus, null si la mesure peut démarrer. */
  private String refusal(String test) {
    RelayService svc = svc();
    if (svc == null) {
      return t("Relais arrêté", "Relay stopped");
    }
    BikeState st = svc.state();
    boolean guiding;
    synchronized (st) {
      guiding = st.navActive || st.navWaiting;
    }
    if (!"dep".equals(test)) {
      return t("Test indisponible dans cette version", "Test not available in this version");
    } else if (run != null) {
      return t("Mesure déjà en cours", "Measurement already running");
    } else if (guiding) {
      return t("Indisponible pendant un guidage", "Unavailable during guidance");
    } else if (!svc.ble().isReady()) {
      return t("Moto non connectée", "Bike not connected");
    }
    return sensorsRefusal(svc);
  }

  /** Mesure des capteurs faite sur le relais, GPS assez rapide (2 s au plus). */
  private static String sensorsRefusal(Context c) {
    double gpsMax = SensorProbe.gpsMaxS(c);
    if (SensorProbe.busy() || SensorProbe.measuredAt(c) == 0 || gpsMax < 0) {
      return t("Faire d'abord la mesure des capteurs", "Measure the sensors first");
    } else if (gpsMax > GPS_MAX_S) {
      return t("GPS trop lent (2 s au plus)", "GPS too slow (2 s at most)");
    }
    return null;
  }

  private boolean listen(Sensor acc) {
    sm.registerListener(accel, acc, SensorManager.SENSOR_DELAY_FASTEST, handler);
    try {
      lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, gps, thread.getLooper());
      return true;
    } catch (SecurityException e) {
      return false;
    }
  }

  /** Arrêt demandé (page) ou imposé (guidage) ; why est noté dans le journal. */
  public synchronized void stop(String why) {
    if (run == null) {
      return;
    }
    stopNow();
    RelayService svc = svc();
    if (svc != null) {
      svc.log(t("Performance : ", "Performance: ") + why);
    }
  }

  private synchronized void stopNow() {
    sm.unregisterListener(accel);
    lm.removeUpdates(gps);
    handler.removeCallbacksAndMessages(null);
    run = null;
    RelayService svc = svc();
    if (svc == null) {
      return;
    }
    if (!shown.isEmpty()) {
      svc.ble().navStopped();
    }
    shown = "";
    BikeState st = svc.state();
    synchronized (st) {
      st.perfJson = "";
    }
  }

  private final SensorEventListener accel =
      new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent e) {
          PerfRun r = current();
          if (r != null) {
            r.accel(e.timestamp, e.values[0], e.values[1], e.values[2]);
          }
        }

        @Override
        public void onAccuracyChanged(Sensor s, int a) {
          // rien
        }
      };

  private final LocationListener gps =
      new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
          PerfRun r = current();
          if (r != null && l.hasSpeed()) { // vitesse Doppler du GPS, horodatée comme les capteurs
            r.gps(l.getElapsedRealtimeNanos(), l.getSpeed());
          }
        }

        @Override
        public void onStatusChanged(String p, int s, Bundle b) {
          // rien
        }

        @Override
        public void onProviderEnabled(String p) {
          // rien
        }

        @Override
        public void onProviderDisabled(String p) {
          stop(t("GPS désactivé", "GPS turned off"));
        }
      };

  private synchronized PerfRun current() {
    return run;
  }

  private final Runnable tick =
      new Runnable() {
        @Override
        public void run() {
          step();
        }
      };

  /** Toutes les 250 ms : étape, essais terminés, tableau de bord, état pour la page. */
  private synchronized void step() {
    PerfRun r = run;
    if (r == null || svc() == null) {
      return;
    }
    long now = SystemClock.elapsedRealtimeNanos();
    r.tick(now);
    if (guiding()) {
      stop(t("guidage lancé, mesure arrêtée", "guidance started, measurement stopped"));
      return;
    }
    r.soc(svc().state().soc);
    saveNew(r);
    if (r.phase() == PerfRun.OFF) {
      stop(t("mesure terminée", "measurement over"));
      return;
    }
    String text = PerfText.text(r, en, mph, now - r.waitAt());
    dash(r, text);
    publish(r, text);
    handler.postDelayed(tick, TICK_MS);
  }

  private static boolean guiding() {
    BikeState st = svc().state();
    synchronized (st) {
      return st.navActive;
    }
  }

  /** Essais terminés depuis le dernier passage : journal de l'appli et journal des trajets. */
  private void saveNew(PerfRun r) {
    List<double[]> res = r.results();
    String[] lab = PerfText.labels(mph);
    RelayService svc = svc();
    while (saved < res.size()) {
      String mode;
      double temp;
      BikeState st = svc.state();
      synchronized (st) {
        mode = st.modeName();
        temp = st.extTempC;
      }
      Journal.Perf p = Journal.Perf.of(res.get(saved), lab.length, type, mph, mode, temp);
      saved++;
      svc.recorder().journal().addPerf(p);
      String txt = PerfText.lines(p.times, lab, en).replace('\n', ' ');
      svc.log(t("Performance : essai ", "Performance: run ") + saved + " · " + txt);
    }
  }

  /** Texte envoyé quand il change, puis répété comme le guidage. */
  private void dash(PerfRun r, String text) {
    long now = SystemClock.elapsedRealtime();
    RelayService svc = svc();
    long keep = svc.guidance().keepaliveSec() * 1000L;
    if (text.equals(shown) && now - sentAt < keep) {
      return;
    }
    int picto = r.phase() == PerfRun.END ? PerfText.PICTO_END : PerfText.PICTO_RUN;
    String d = Proto.dashText(text);
    byte[] payload = Proto.navPayload(picto, 0, d, "", 0, midnight());
    svc.ble().sendNav(Proto.frame(Proto.T_NAV, payload), keep);
    shown = text;
    sentAt = now;
  }

  /** Minuit (heure locale) : la moto convertit l'heure UTC reçue et affiche 00:00. */
  static long midnight() {
    Calendar c = Calendar.getInstance();
    c.set(Calendar.HOUR_OF_DAY, 0);
    c.set(Calendar.MINUTE, 0);
    c.set(Calendar.SECOND, 0);
    c.set(Calendar.MILLISECOND, 0);
    return c.getTimeInMillis();
  }

  /** État pour la page : étape, essai, résultats, texte du tableau de bord. */
  private void publish(PerfRun r, String text) {
    String json = PerfJson.of(r, type, mph, text);
    BikeState st = svc().state();
    synchronized (st) {
      st.perfJson = json;
    }
  }
}
