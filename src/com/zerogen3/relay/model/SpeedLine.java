package com.zerogen3.relay.model;

/** Ligne limite et vitesse GPS du tableau de bord (0.9.31). */
public final class SpeedLine {
  private SpeedLine() {}

  private static String unit(int kmh, boolean mph) {
    return String.valueOf(mph ? Math.round(kmh / 1.609344) : kmh);
  }

  /**
   * « Limit. 50 · GPS 47 » (« Lim. » au-delà de 19 car.), vitesse seule « GPS : 47 km/h », « - » si
   * inconnue ; gps = SpeedLimit.NO_GPS : limite seule.
   */
  public static String label(int kmh, int gps, String lang, boolean mph) {
    if (gps == SpeedLimit.NO_GPS) {
      return SpeedLimit.limitLabel(kmh, lang, mph);
    }
    String g = gps < 0 ? "-" : unit(gps, mph);
    if (kmh == 0 || kmh < SpeedLimit.UNKNOWN) {
      return Lang.in(lang, "gps") + g + (mph ? " mph" : " km/h");
    }
    String tail = (kmh == SpeedLimit.UNKNOWN ? "-" : unit(kmh, mph)) + " · GPS " + g;
    String t = Lang.in(lang, "limitShort") + tail;
    return t.length() <= SpeedLimit.LINE ? t : Lang.in(lang, "limitShorter") + tail;
  }
}
