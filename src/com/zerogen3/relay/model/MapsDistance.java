package com.zerogen3.relay.model;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Distances écrites par Google Maps, lues par MapsDecoder (0.12.7).
 *
 * <p>Exemples : 250 m, 1,2 km, 1,000 ft, 300 yd, 0.5 mi.
 */
public final class MapsDistance {
  private MapsDistance() {}

  /** Nombre : chiffres, séparateurs, espaces (normale, insécable, insécable fine). */
  private static final String NUM = "^(\\d(?:[\\d.,\\s\\u00a0\\u202f]*\\d)?)";

  private static final String SP = "[\\s\\u00a0\\u202f]";
  private static final String UNITS = "m|km|mi|ft|yd";

  /** Unité collée au nombre : seulement une unité connue (« 12:06 » et « 1h05 » refusés). */
  private static final Pattern HEAD =
      Pattern.compile(NUM + "(?:" + SP + "+(\\p{L}*)|(" + UNITS + "))?(?=" + SP + "|\\W*$)");

  private static final Pattern WHOLE = Pattern.compile(NUM + SP + "*(?:" + UNITS + ")$");

  /** Vrai si le texte entier est une distance. */
  public static boolean matches(String s) {
    return WHOLE.matcher(s.trim().toLowerCase(Locale.ROOT)).matches();
  }

  /** Distance en mètres au début du texte ; NumberFormatException s'il n'y en a pas. */
  public static int meters(String s) {
    Matcher m = HEAD.matcher(s.trim().toLowerCase(Locale.ROOT));
    if (!m.find()) {
      throw new NumberFormatException("distance");
    }
    return (int) (number(m.group(1)) * unit(m.group(2) != null ? m.group(2) : m.group(3)));
  }

  private static float unit(String u) {
    switch (u == null ? "" : u) {
      case "km":
        return 1000f;
      case "mi":
        return 1609.34f;
      case "ft":
        return 0.3048f;
      case "yd":
        return 0.9144f;
      default:
        return 1f;
    }
  }

  /**
   * « 1,2 » ou « 1.2 » : décimale. « 1,000 » ou « 1.250 » : milliers, car Maps n'écrit jamais trois
   * décimales ; « 0,250 » reste une décimale.
   */
  private static float number(String txt) {
    String n = txt.replaceAll("[\\s\\u00a0\\u202f]", "");
    if (n.matches("[1-9]\\d{0,2}([.,]\\d{3})+")) {
      return Float.parseFloat(n.replaceAll("[.,]", ""));
    }
    int dec = Math.max(n.lastIndexOf('.'), n.lastIndexOf(','));
    if (dec < 0) {
      return Float.parseFloat(n);
    }
    return Float.parseFloat(
        n.substring(0, dec).replaceAll("[.,]", "") + "." + n.substring(dec + 1));
  }
}
