package com.zerogen3.relay.model;

import com.zerogen3.relay.ble.Proto;
import java.util.List;
import java.util.Locale;

/**
 * Limitations de vitesse OpenStreetMap (étiquette maxspeed) : partie Java pure (analyse et choix de
 * la route la plus proche). La requête réseau Overpass est faite côté Android (SpeedLimitFetcher).
 */
public final class SpeedLimit {
  /** Limite demandée sur le tableau de bord mais inconnue : « - km/h » (tiret simple, 0.9.33). */
  public static final int UNKNOWN = -1;

  private SpeedLimit() {}

  /** Requête Overpass : routes à moins de 30 m portant une limite, avec leur géométrie. */
  public static String overpassQuery(double lat, double lon) {
    return String.format(
        Locale.US,
        "[out:json][timeout:10];way(around:30,%.6f,%.6f)[highway][maxspeed];out tags geom;",
        lat,
        lon);
  }

  /**
   * Valeur maxspeed OSM -> km/h ; 0 si inconnue ou non numérique. Gère « 50 », « 50 km/h », « 30
   * mph », les zones françaises (FR:urban, FR:rural, FR:motorway, FR:zone30) et « walk ».
   */
  public static int parse(String v) {
    if (v == null) {
      return 0;
    }
    v = v.trim().toLowerCase(Locale.ROOT);
    int semi = v.indexOf(';'); // « 50;30 » (valeurs multiples) : on garde la première
    if (semi > 0) {
      v = v.substring(0, semi).trim();
    }
    if (v.equals("fr:urban")) {
      return 50;
    }
    if (v.equals("fr:rural")) {
      return 80; // 80 km/h par défaut sur le réseau secondaire depuis 2018 (90 si l'autorité locale
      // l'a relevée : alors tagué « 90 »)
    }
    if (v.equals("fr:motorway")) {
      return 130;
    }
    if (v.equals("fr:zone30") || v.equals("fr:zone:30")) {
      return 30;
    }
    if (v.equals("fr:walk") || v.equals("walk")) {
      return 6;
    }
    try {
      if (v.endsWith("mph")) {
        return Math.round(Integer.parseInt(v.replace("mph", "").trim()) * 1.609f);
      }
      return Integer.parseInt(v.replace("km/h", "").replace("kmh", "").trim());
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /** Route candidate : limite et polyligne (lat, lon alternés). */
  public static final class Way {
    public final int kmh;
    public final double[] pts;

    public Way(int kmh, double[] pts) {
      this.kmh = kmh;
      this.pts = pts;
    }
  }

  /**
   * Limite de la route la plus proche du point (distance au segment le plus proche), 0 si aucune.
   */
  public static int nearest(List<Way> ways, double lat, double lon) {
    double best = Double.MAX_VALUE;
    int kmh = 0;
    for (Way w : ways) {
      if (w.kmh <= 0) {
        continue;
      }
      for (int i = 0; i + 3 < w.pts.length; i += 2) {
        double d = segDist(lat, lon, w.pts[i], w.pts[i + 1], w.pts[i + 2], w.pts[i + 3]);
        if (d < best) {
          best = d;
          kmh = w.kmh;
        }
      }
      if (w.pts.length == 2) {
        double d = segDist(lat, lon, w.pts[0], w.pts[1], w.pts[0], w.pts[1]);
        if (d < best) {
          best = d;
          kmh = w.kmh;
        }
      }
    }
    return kmh;
  }

  /** Distance approximative (m) d'un point à un segment, en projection locale équirectangulaire. */
  public static double segDist(
      double lat, double lon, double la1, double lo1, double la2, double lo2) {
    double k = Math.cos(Math.toRadians(lat)) * 111320.0, m = 110540.0;
    double px = (lon - lo1) * k, py = (lat - la1) * m, sx = (lo2 - lo1) * k, sy = (la2 - la1) * m;
    double len2 = sx * sx + sy * sy;
    double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, (px * sx + py * sy) / len2));
    double dx = px - t * sx, dy = py - t * sy;
    return Math.sqrt(dx * dx + dy * dy);
  }

  /** Distance (m) entre deux points. */
  public static double dist(double la1, double lo1, double la2, double lo2) {
    return segDist(la1, lo1, la2, lo2, la2, lo2);
  }

  /**
   * Largeur d'une ligne du tableau de bord (photo : « dddd eeee ffff gggg » = 19 caractères ;
   * police proportionnelle).
   */
  public static final int LINE = 19;

  /**
   * Mise en page validée sur la moto (page v40, étape 10) : rue / ligne vide / alerte / limite. La
   * rue est ramenée à une ligne pour que la limite reste visible ; sans limite ni alerte : la rue
   * seule (2 lignes possibles).
   *
   * @param alert texte d'alerte (ex. « Radar 80 · 300 m »), null si aucune
   */
  public static String layout(int kmh, String street, String alert) {
    return layout(kmh, street, alert, false, false);
  }

  /**
   * Libellé de la limite : « Limit. : 50 km/h » (français) ou « Limit: 31 mph » (anglais) ; 16 car.
   * max : tient sur une ligne de 19. UNKNOWN : « - km/h » ; 0 : pas de ligne.
   */
  public static String limitLabel(int kmh, boolean en, boolean mph) {
    if (kmh == 0 || kmh < UNKNOWN) {
      return "";
    }
    String n = kmh == UNKNOWN ? "-" : String.valueOf(mph ? Math.round(kmh / 1.609344) : kmh);
    String v = n + (mph ? " mph" : " km/h");
    return (en ? "Limit: " : "Limit. : ") + v;
  }

  /** Vitesse GPS non affichée (option « Vitesse GPS sur le tableau de bord » décochée). */
  public static final int NO_GPS = Integer.MIN_VALUE;

  /** Même mise en page, avec la langue et l'unité choisies sur le relais. */
  public static String layout(int kmh, String street, String alert, boolean en, boolean mph) {
    return layout(kmh, NO_GPS, street, alert, en, mph);
  }

  /** Mise en page avec la vitesse GPS (gps en km/h, -1 inconnue, NO_GPS non affichée). */
  public static String layout(
      int kmh, int gps, String street, String alert, boolean en, boolean mph) {
    String a = alert == null ? "" : Proto.fitLine(Proto.dashText(alert).replace('\n', ' '), LINE);
    String lim = SpeedLine.label(kmh, gps, en, mph);
    String st = Proto.dashText(street == null ? "" : street).replace('\n', ' ');
    if (a.isEmpty() && lim.isEmpty()) {
      return Proto.dashText(st);
    }
    st =
        Proto.fitLine(
            st,
            a.isEmpty()
                ? 2 * LINE
                : LINE); // sans alerte : rue sur 2 lignes max (5 lignes au total, validé v43)
    String tail = (a.isEmpty() ? "" : a + "\n") + lim;
    tail = tail.replaceAll("\n+$", "");
    String t = st + "\n\n" + tail;
    while ((t.length() > 53 || t.getBytes(java.nio.charset.Charset.forName("UTF-8")).length > 53)
        && st.length() > 0) { // 53 car. / 53 octets (accents : 2 octets)
      st = Proto.fitLine(st, st.length() - 1);
      t = st + "\n\n" + tail;
    }
    return t;
  }

  /** Compatibilité : limite seule. */
  public static String prefix(int kmh, String street) {
    return layout(kmh, street, null);
  }

  public static String prefix(int kmh, String street, boolean en, boolean mph) {
    return layout(kmh, street, null, en, mph);
  }
}
