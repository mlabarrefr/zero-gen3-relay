package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Météo d'un trajet (0.11.7), d'après Open-Meteo toutes les 15 min : pluie (cumul des 15 min
 * précédentes), vent (vitesse, direction d'où il vient), et vent sur le trajet, de face (positif)
 * ou de dos (négatif), pondéré par la distance. Le cap vient de deux positions espacées d'au moins
 * 50 m ; seule la dernière position est gardée, en mémoire, puis oubliée en fin de trajet.
 */
public final class TripWeather {
  /** Distance minimale entre deux positions pour calculer un cap (m). */
  static final double STEP_M = 50;

  private double rainMm;
  private double rainMax;
  private double windSum;
  private double windX;
  private double windY;
  private int windN;
  private double headSum;
  private double headDist;
  private double windNow = Double.NaN;
  private double fromNow;
  private double lastLat = Double.NaN;
  private double lastLon;

  void reset() {
    rainMm = 0;
    rainMax = 0;
    windSum = 0;
    windX = 0;
    windY = 0;
    windN = 0;
    headSum = 0;
    headDist = 0;
    windNow = Double.NaN;
    lastLat = Double.NaN;
  }

  /** Relevé Open-Meteo : pluie des 15 min (mm), vent (km/h), direction d'où il vient (°). */
  void sample(double rain15Mm, double windKmh, double fromDeg) {
    rainMm += Math.max(0, rain15Mm);
    rainMax = Math.max(rainMax, rain15Mm * 4);
    windSum += windKmh;
    double r = Math.toRadians(fromDeg);
    windX += windKmh * Math.sin(r);
    windY += windKmh * Math.cos(r);
    windN++;
    windNow = windKmh;
    fromNow = fromDeg;
  }

  /** Position de la moto : cap, puis part du vent de face ou de dos sur ce tronçon. */
  void move(double lat, double lon) {
    if (Double.isNaN(lastLat)) {
      lastLat = lat;
      lastLon = lon;
      return;
    }
    double d = meters(lastLat, lastLon, lat, lon);
    if (d < STEP_M) {
      return;
    }
    if (!Double.isNaN(windNow)) {
      double cap = bearing(lastLat, lastLon, lat, lon);
      headSum += windNow * Math.cos(Math.toRadians(fromNow - cap)) * d;
      headDist += d;
    }
    lastLat = lat;
    lastLon = lon;
  }

  static double meters(double la1, double lo1, double la2, double lo2) {
    double r = Math.PI / 180;
    double dlat = (la2 - la1) * r;
    double dlon = (lo2 - lo1) * r;
    double h =
        Math.sin(dlat / 2) * Math.sin(dlat / 2)
            + Math.cos(la1 * r) * Math.cos(la2 * r) * Math.sin(dlon / 2) * Math.sin(dlon / 2);
    return 12742000 * Math.asin(Math.min(1, Math.sqrt(h)));
  }

  /** Cap de 1 vers 2, en degrés (0 = nord, 90 = est). */
  static double bearing(double la1, double lo1, double la2, double lo2) {
    double r = Math.PI / 180;
    double y = Math.sin((lo2 - lo1) * r) * Math.cos(la2 * r);
    double x =
        Math.cos(la1 * r) * Math.sin(la2 * r)
            - Math.sin(la1 * r) * Math.cos(la2 * r) * Math.cos((lo2 - lo1) * r);
    return (Math.toDegrees(Math.atan2(y, x)) + 360) % 360;
  }

  /** Champs ajoutés à la ligne du trajet (après ceux de TripPower), vides sans relevé. */
  String line() {
    if (windN == 0) {
      return "||||";
    }
    double dir = (Math.toDegrees(Math.atan2(windX, windY)) + 360) % 360;
    String head = headDist > 0 ? String.format(Locale.ROOT, "%.1f", headSum / headDist) : "";
    return String.format(
        Locale.ROOT, "%.1f|%.1f|%.0f|%.0f|%s", rainMm, rainMax, windSum / windN, dir, head);
  }

  /** Lit les champs ajoutés (trajets à partir de la 0.11.7) ; sinon rien. */
  static void read(Journal.Trip t, String[] p, int at) {
    if (p.length < at + 5 || p[at].length() == 0) {
      return;
    }
    t.rainMm = Double.parseDouble(p[at]);
    t.rainMax = Double.parseDouble(p[at + 1]);
    t.windKmh = Integer.parseInt(p[at + 2]);
    t.windDir = Integer.parseInt(p[at + 3]);
    t.windHead = p[at + 4].length() > 0 ? Double.parseDouble(p[at + 4]) : Double.NaN;
  }
}
