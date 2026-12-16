package com.zerogen3.relay.service;

import static com.zerogen3.relay.ui.I18n.t;

import android.content.Context;
import android.content.SharedPreferences;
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
import android.os.Looper;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Dates;
import com.zerogen3.relay.model.RateStats;
import com.zerogen3.relay.model.SensorReport;
import com.zerogen3.relay.ui.I18n;

/**
 * Étape « Capteurs » de l'installation (0.10.3) : fréquence maximale du GPS seul (10 s à partir de
 * la première position, attendue 60 s au plus), puis de l'accéléromètre et du gyroscope (5 s
 * chacun, au rythme le plus rapide). Refusée pendant un guidage, arrêtée au-delà de 5 km/h.
 * Résultat gardé dans les préférences et noté dans le journal (sans coordonnées).
 */
public final class SensorProbe {
  static final long GPS_MS = 10000;
  static final long FIX_WAIT_MS = 60000;
  static final long SENSOR_MS = 5000;
  static final float MAX_SPEED_MS = 5f / 3.6f;
  static final String K_AT = "sensorsAt";
  static final String K_BRIEF = "sensorsBrief";
  static final String K_GPS_MAX = "sensorsGpsMax";

  private static SensorProbe current;

  private final Context ctx;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final SensorReport rep = new SensorReport();
  private final LocationManager lm;
  private final SensorManager sm;
  private final HandlerThread sensorThread = new HandlerThread("capteurs");
  private volatile String phase = "";
  private long phaseEnd;
  private long fixAt;

  private SensorProbe(Context c) {
    ctx = c.getApplicationContext();
    lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
    sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
  }

  /** Lance la mesure ; renvoie un message de refus, ou null si elle démarre. */
  public static synchronized String start(Context c) {
    if (current != null) {
      return t("Mesure déjà en cours", "Measurement already running");
    }
    if (guiding()) {
      return t("Guidage en cours : mesure impossible", "Guidance running: cannot measure");
    }
    SensorProbe p = new SensorProbe(c);
    if (p.lm == null || !p.lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
      return t("GPS désactivé : activer la localisation", "GPS off: turn location on");
    }
    current = p;
    p.startGps();
    return null;
  }

  /** Avancement lisible, ou "" si aucune mesure n'est en cours. */
  public static synchronized String progress() {
    if (current == null) {
      return "";
    }
    long left = Math.max(0, (current.phaseEnd - System.currentTimeMillis() + 999) / 1000);
    return current.phase + " (" + left + " s)";
  }

  /** Mesure en cours. */
  public static synchronized boolean busy() {
    return current != null;
  }

  /** Dernier résultat : « Mesuré le 14/12/2026 : GPS 1,0 Hz · … », ou "" si jamais mesuré. */
  public static String last(Context c) {
    SharedPreferences p = Checks.prefs(c);
    long at = p.getLong(K_AT, 0);
    if (at == 0) {
      return "";
    }
    return t("Mesuré le ", "Measured on ") + Dates.day(at) + " : " + p.getString(K_BRIEF, "");
  }

  /** Date de la dernière mesure (ms), 0 si jamais mesuré. */
  public static long measuredAt(Context c) {
    return Checks.prefs(c).getLong(K_AT, 0);
  }

  /**
   * Plus long intervalle entre deux positions GPS lors de la dernière mesure (s) ; -1 si inconnu
   * (mesure faite avant la 0.11.0, ou moins de deux positions).
   */
  public static double gpsMaxS(Context c) {
    float v = Checks.prefs(c).getFloat(K_GPS_MAX, -1f);
    return v > 0 ? v : -1;
  }

  private static boolean guiding() {
    RelayService s = RelayService.instance;
    return s != null && s.state().navActive;
  }

  // ---------- GPS ----------

  private final LocationListener gpsListener =
      new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
          onFix(l);
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
          // rien : seules les positions comptent
        }

        @Override
        public void onProviderEnabled(String provider) {
          // rien
        }

        @Override
        public void onProviderDisabled(String provider) {
          stop(t("GPS désactivé pendant la mesure", "GPS turned off during measurement"));
        }
      };

  private void startGps() {
    String wait = t("Attente de la première position GPS", "Waiting for the first GPS fix");
    setPhase(wait, FIX_WAIT_MS);
    try {
      lm.requestLocationUpdates(
          LocationManager.GPS_PROVIDER, 0, 0, gpsListener, Looper.getMainLooper());
    } catch (SecurityException e) {
      stop(t("Localisation non autorisée", "Location not allowed"));
      return;
    }
    main.postDelayed(noFix, FIX_WAIT_MS);
  }

  private final Runnable noFix =
      new Runnable() {
        @Override
        public void run() {
          stop(
              t(
                  "Pas de position GPS en 60 s : à faire en extérieur",
                  "No GPS fix in 60 s: do it outdoors"));
        }
      };

  private void onFix(Location l) {
    if (guiding() || (l.hasSpeed() && l.getSpeed() > MAX_SPEED_MS)) {
      stop(
          guiding()
              ? t("Guidage lancé : mesure arrêtée", "Guidance started: measurement stopped")
              : t(
                  "Téléphone en mouvement (plus de 5 km/h) : mesure arrêtée",
                  "Phone moving (over 5 km/h): measurement stopped"));
      return;
    }
    if (fixAt == 0) {
      fixAt = System.currentTimeMillis();
      main.removeCallbacks(noFix);
      setPhase(t("Mesure du GPS", "Measuring GPS"), GPS_MS);
      main.postDelayed(gpsDone, GPS_MS);
    }
    rep.gps.add(l.getElapsedRealtimeNanos());
    if (l.hasAccuracy()) {
      rep.accSum += l.getAccuracy();
      rep.accN++;
    }
    Bundle x = l.getExtras();
    if (x != null && x.containsKey("satellites")) {
      rep.sats = x.getInt("satellites");
    }
  }

  private final Runnable gpsDone =
      new Runnable() {
        @Override
        public void run() {
          lm.removeUpdates(gpsListener);
          rep.gpsSeconds = (int) (GPS_MS / 1000);
          sensorThread.start();
          measure(Sensor.TYPE_ACCELEROMETER, rep.accel, true);
        }
      };

  // ---------- Accéléromètre, gyroscope ----------

  private void measure(final int type, final RateStats into, final boolean accel) {
    Sensor s = sm == null ? null : sm.getDefaultSensor(type);
    double max = s == null ? -1 : s.getMinDelay() > 0 ? 1e6 / s.getMinDelay() : 0;
    if (accel) {
      rep.accelMax = max;
    } else {
      rep.gyroMax = max;
    }
    final SensorEventListener sl = new Counter(into);
    if (s != null) {
      Handler on = new Handler(sensorThread.getLooper());
      sm.registerListener(sl, s, SensorManager.SENSOR_DELAY_FASTEST, on);
    }
    String what =
        accel
            ? t("Mesure de l'accéléromètre", "Measuring accelerometer")
            : t("Mesure du gyroscope", "Measuring gyroscope");
    setPhase(what, s == null ? 0 : SENSOR_MS);
    main.postDelayed(
        new Runnable() {
          @Override
          public void run() {
            sm.unregisterListener(sl);
            if (accel) {
              measure(Sensor.TYPE_GYROSCOPE, rep.gyro, false);
            } else {
              finish();
            }
          }
        },
        s == null ? 0 : SENSOR_MS);
  }

  /** Compte les mesures d'un capteur (horodatages en ns). */
  private static final class Counter implements SensorEventListener {
    private final RateStats into;

    Counter(RateStats into) {
      this.into = into;
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
      synchronized (into) {
        into.add(e.timestamp);
      }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
      // rien
    }
  }

  // ---------- Fin ----------

  private void finish() {
    boolean en = I18n.en;
    Checks.prefs(ctx).edit()
        .putLong(K_AT, System.currentTimeMillis())
        .putString(K_BRIEF, rep.brief(en))
        .putFloat(K_GPS_MAX, (float) rep.gps.maxS())
        .apply();
    end(t("Capteurs : ", "Sensors: ") + rep.full(en));
  }

  private void stop(String why) {
    main.removeCallbacks(noFix);
    main.removeCallbacks(gpsDone);
    lm.removeUpdates(gpsListener);
    end(t("Capteurs : ", "Sensors: ") + why);
  }

  private void end(String line) {
    if (sensorThread != null) {
      sensorThread.quit();
    }
    RelayService s = RelayService.instance;
    if (s != null) {
      s.log(line);
    }
    synchronized (SensorProbe.class) {
      current = null;
      lastMsg = line;
    }
  }

  private static String lastMsg = "";

  /** Dernier message de fin (résultat ou raison de l'arrêt), pour l'écran. */
  public static synchronized String lastMessage() {
    return lastMsg;
  }

  private void setPhase(String p, long ms) {
    phase = p;
    phaseEnd = System.currentTimeMillis() + ms;
  }
}
