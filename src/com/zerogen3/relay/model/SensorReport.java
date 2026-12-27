package com.zerogen3.relay.model;

/**
 * Résultat de l'étape « Capteurs » (0.10.3) : GPS seul, accéléromètre, gyroscope. Texte complet
 * pour le journal (sans coordonnées), texte court pour les Réglages.
 */
public final class SensorReport {
  public final RateStats gps = new RateStats();
  public final RateStats accel = new RateStats();
  public final RateStats gyro = new RateStats();

  /** Somme des précisions GPS (m) et nombre de positions qui en donnent une. */
  public double accSum;

  public int accN;

  /** Satellites utilisés (dernière valeur donnée par le GPS, -1 si inconnu). */
  public int sats = -1;

  /** Durée de mesure du GPS (s), pour le texte. */
  public int gpsSeconds;

  /** Fréquence maximale annoncée par le capteur (Hz) ; 0 si inconnue, -1 si capteur absent. */
  public double accelMax;

  public double gyroMax;

  /** Texte court : GPS 1,0 Hz · accéléromètre 200 Hz · gyroscope 200 Hz. */
  public String brief(boolean en) {
    return "GPS "
        + RateStats.hzText(gps.hz(), en)
        + " · "
        + sensor(en ? "accelerometer" : "accéléromètre", accel, accelMax, en, false)
        + " · "
        + sensor("gyroscope", gyro, gyroMax, en, false);
  }

  /** Texte complet pour le journal. */
  public String full(boolean en) {
    StringBuilder s = new StringBuilder("GPS ").append(RateStats.hzText(gps.hz(), en));
    s.append(" (")
        .append(gps.count())
        .append(en ? " fixes in " : " positions en ")
        .append(gpsSeconds)
        .append(" s");
    if (gps.count() >= 2) {
      s.append(en ? ", interval " : ", intervalle ")
          .append(RateStats.secText(gps.minS(), en))
          .append(en ? " to " : " à ")
          .append(RateStats.secText(gps.maxS(), en))
          .append(" s");
    }
    s.append(')');
    if (accN > 0) {
      s.append(en ? ", accuracy " : Lang.tr(", précision ", ", accuracy "))
          .append(Math.round(accSum / accN))
          .append(" m");
    }
    if (sats >= 0) {
      s.append(", ").append(sats).append(" satellites");
    }
    String acc = en ? "accelerometer" : "accéléromètre";
    s.append(" · ").append(sensor(acc, accel, accelMax, en, true));
    s.append(" · ").append(sensor("gyroscope", gyro, gyroMax, en, true));
    return s.toString();
  }

  private static String sensor(String name, RateStats r, double max, boolean en, boolean detail) {
    if (max < 0) {
      return name + " absent";
    }
    String txt = name + " " + RateStats.hzText(r.hz(), en);
    if (detail && max > 0) {
      txt += (en ? " (rated " : " (annoncé ") + RateStats.hzText(max, en) + " max)";
    }
    return txt;
  }
}
