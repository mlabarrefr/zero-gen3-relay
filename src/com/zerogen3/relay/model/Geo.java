package com.zerogen3.relay.model;

/**
 * Distances sur le terrain (Java pur) : projection locale équirectangulaire, précise sur les
 * distances utiles au relais (quelques km). Seul calcul de distance du relais ; la page fait le
 * même (geoKm, 0.11.10).
 */
public final class Geo {
  /** Mètres par degré de latitude. */
  public static final double M_LAT = 110540.0;

  /** Mètres par degré de longitude à l'équateur. */
  public static final double M_LON = 111320.0;

  /** Cosinus minimal (pôles) pour ne pas diviser par zéro. */
  static final double MIN_COS = 0.01;

  private Geo() {}

  /** Mètres par degré de longitude à cette latitude. */
  public static double metersLon(double lat) {
    return M_LON * Math.max(MIN_COS, Math.cos(Math.toRadians(lat)));
  }

  /** Distance approximative (m) d'un point à un segment. */
  public static double segDist(
      double lat, double lon, double la1, double lo1, double la2, double lo2) {
    double k = metersLon(lat);
    double px = (lon - lo1) * k;
    double py = (lat - la1) * M_LAT;
    double sx = (lo2 - lo1) * k;
    double sy = (la2 - la1) * M_LAT;
    double len2 = sx * sx + sy * sy;
    double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, (px * sx + py * sy) / len2));
    return Math.hypot(px - t * sx, py - t * sy);
  }

  /** Distance (m) entre deux points. */
  public static double dist(double la1, double lo1, double la2, double lo2) {
    return segDist(la1, lo1, la2, lo2, la2, lo2);
  }
}
