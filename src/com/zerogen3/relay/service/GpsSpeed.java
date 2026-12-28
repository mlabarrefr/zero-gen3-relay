package com.zerogen3.relay.service;

import com.zerogen3.relay.ui.I18n;
import java.util.Locale;

/**
 * Vitesse GPS du tableau de bord (0.12.3) : gardée à part de la position. Une position sans vitesse
 * (Wi-Fi, antennes) n'efface plus la dernière vitesse reçue ; au-delà de 6 s, vitesse inconnue.
 */
public final class GpsSpeed {
  /** Précision maximale de la position qui donne la vitesse (m), comme pour la limite. */
  static final float MAX_ACC_M = PhoneLocation.MAX_ACCURACY_M;

  static final long MAX_AGE_MS = 6000;
  static final float MS_TO_KMH = 3.6f;

  private float speedMs = -1;
  private long at;
  private int gps;
  private int others;
  private int withSpeed;
  private float accMin;
  private float accMax;

  /** Position reçue d'une source, même refusée ailleurs ; vitesse en m/s, -1 si absente. */
  public synchronized void offer(String src, boolean hasAcc, float accM, float speed, long now) {
    if (PhoneLocation.SRC_GPS.equals(src)) {
      accMin = gps == 0 ? accM : Math.min(accMin, accM);
      accMax = gps == 0 ? accM : Math.max(accMax, accM);
      gps++;
    } else {
      others++;
    }
    if (speed < 0) {
      return;
    }
    withSpeed++;
    if (hasAcc && accM <= MAX_ACC_M && now >= at) {
      speedMs = speed;
      at = now;
    }
  }

  /** Vitesse en km/h, -1 si inconnue ou vieille de plus de 6 s. */
  public synchronized int kmh(long now) {
    return speedMs >= 0 && now - at <= MAX_AGE_MS ? Math.round(speedMs * MS_TO_KMH) : -1;
  }

  private String value(long now) {
    int v = kmh(now);
    return v < 0 ? "-" : v + " km/h";
  }

  private String accuracy() {
    return gps == 0
        ? ""
        : String.format(
            Locale.FRANCE,
            I18n.t(", précision %d à %d m", ", accuracy %d to %d m"),
            Math.round(accMin),
            Math.round(accMax));
  }

  private String line(long now) {
    return String.format(
        Locale.FRANCE,
        I18n.t(
            "Mesure vitesse GPS (1 min) : %d positions GPS%s, %d d'autres sources,"
                + " %d avec vitesse, valeur %s",
            "GPS speed measurement (1 min): %d GPS positions%s, %d from other sources,"
                + " %d with a speed, value %s"),
        gps,
        accuracy(),
        others,
        withSpeed,
        value(now));
  }

  private void reset() {
    gps = 0;
    others = 0;
    withSpeed = 0;
  }

  /** Résumé depuis le dernier appel, pour le journal (mesure des envois) ; aucune position. */
  public synchronized String takeLine(long now) {
    String text = line(now);
    reset();
    return text;
  }
}
