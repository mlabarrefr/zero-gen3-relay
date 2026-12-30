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
  public String brief(String lang) {
    return "GPS "
        + RateStats.hzText(gps.hz(), lang)
        + " · "
        + sensor(Lang.in(lang, "accelerometer"), accel, accelMax, lang, false)
        + " · "
        + sensor(Lang.in(lang, "gyroscope"), gyro, gyroMax, lang, false);
  }

  /** Texte complet pour le journal. */
  public String full(String lang) {
    StringBuilder s = new StringBuilder("GPS ").append(RateStats.hzText(gps.hz(), lang));
    s.append(" (")
        .append(gps.count())
        .append(Lang.in(lang, "fixes"))
        .append(gpsSeconds)
        .append(" s");
    if (gps.count() >= 2) {
      s.append(Lang.in(lang, "interval"))
          .append(RateStats.secText(gps.minS(), lang))
          .append(Lang.in(lang, "to"))
          .append(RateStats.secText(gps.maxS(), lang))
          .append(" s");
    }
    s.append(')');
    if (accN > 0) {
      s.append(Lang.in(lang, "accuracy")).append(Math.round(accSum / accN)).append(" m");
    }
    if (sats >= 0) {
      s.append(", ").append(sats).append(Lang.in(lang, "satellites"));
    }
    String acc = Lang.in(lang, "accelerometer");
    s.append(" · ").append(sensor(acc, accel, accelMax, lang, true));
    s.append(" · ").append(sensor(Lang.in(lang, "gyroscope"), gyro, gyroMax, lang, true));
    return s.toString();
  }

  private static String sensor(String name, RateStats r, double max, String lang, boolean detail) {
    if (max < 0) {
      return name + Lang.in(lang, "absent");
    }
    String txt = name + " " + RateStats.hzText(r.hz(), lang);
    if (detail && max > 0) {
      txt += Lang.in(lang, "rated") + RateStats.hzText(max, lang) + " max)";
    }
    return txt;
  }
}
