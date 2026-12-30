package com.zerogen3.relay.service;

import com.zerogen3.relay.ui.I18n;
import java.util.Locale;

/** Noms et liens des zones Geofabrik (0.9.38) : code, nom lisible, lien accepté. */
final class GfNames {
  static final int CODE_MAX = 40;
  static final String PREFIX = "GF-";

  private GfNames() {}

  /** Code de zone d'une région Geofabrik (« aquitaine » → « GF-AQUITAINE »). */
  static String code(String id) {
    String c = id.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "-").replaceAll("^-|-$", "");
    c = c.length() > CODE_MAX ? c.substring(0, CODE_MAX) : c;
    return PREFIX + (c.isEmpty() ? "EXTRAIT" : c);
  }

  /** Code de zone Geofabrik valable (fichiers, sauvegarde). */
  static boolean validCode(String c) {
    return c != null && c.matches("^GF-[A-Z0-9-]{1," + CODE_MAX + "}$");
  }

  /** Nom lisible d'un identifiant (« ile-de-france » → « Ile de france »). */
  static String title(String id) {
    String s = id.replace('-', ' ').replace('_', ' ').trim();
    if (s.isEmpty()) {
      return I18n.t("osmExtract");
    }
    return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
  }

  /** Lien accepté : fichier .osm.pbf sur le site de Geofabrik (https). */
  static boolean validUrl(String u) {
    return u != null
        && !u.contains("..")
        && u.matches("^https://download\\.geofabrik\\.de/[A-Za-z0-9/_-]+\\.osm\\.pbf$");
  }

  /** Région tirée du nom de fichier ou du lien (« …/aquitaine-latest.osm.pbf » → « aquitaine »). */
  static String stem(String fileName) {
    String n = fileName == null ? "" : fileName.replaceAll(".*[/\\\\]", "");
    n = n.replaceAll("(?i)(-latest)?(-\\d{6})?\\.osm\\.pbf$", "");
    return n.replaceAll("[^A-Za-z0-9_-]", "");
  }
}
