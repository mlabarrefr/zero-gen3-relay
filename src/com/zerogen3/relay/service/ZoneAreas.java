package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.OsmJson;
import com.zerogen3.relay.ui.I18n;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Zones administratives pour les limites hors ligne (0.9.33) : requêtes Overpass, zones qui
 * contiennent une position (code ISO 3166-2), subdivisions de la région proposées sur la page.
 */
final class ZoneAreas {
  static final int SMALL_READ_MS = 30000;
  static final String ROADS = com.zerogen3.relay.model.PbfLimits.ROADS;

  private ZoneAreas() {}

  /** Code ISO 3166-2 acceptable (« FR-33 », « ES-MA ») : rien d'autre n'entre dans la requête. */
  static boolean validCode(String c) {
    return c != null && c.matches("^[A-Z]{2}-[A-Z0-9]{1,3}$");
  }

  static String areasQuery(double lat, double lon) {
    return String.format(
        Locale.US,
        "[out:json][timeout:25];is_in(%.5f,%.5f)->.a;"
            + "area.a[boundary=administrative][\"ISO3166-2\"];out tags;",
        lat,
        lon);
  }

  static String subsQuery(String region, int level) {
    return "[out:json][timeout:60];area[\"ISO3166-2\"=\""
        + region
        + "\"]->.r;rel(area.r)[boundary=administrative][admin_level="
        + level
        + "][\"ISO3166-2\"];out tags;";
  }

  static String zoneQuery(String code) {
    return "[out:json][timeout:280];area[\"ISO3166-2\"=\""
        + code
        + "\"]->.a;way(area.a)[highway~\""
        + ROADS
        + "\"][maxspeed];out tags geom;";
  }

  /** Zone administrative : code, nom, niveau. */
  static final class Area {
    final String code;
    final String name;
    final int level;

    Area(String code, String name, int level) {
      this.code = code;
      this.name = name;
      this.level = level;
    }
  }

  /** Zones administratives d'une réponse Overpass « out tags » (codes non valides écartés). */
  @SuppressWarnings("unchecked")
  static List<Area> areas(String json) throws IOException {
    final List<Area> out = new ArrayList<Area>();
    OsmJson.read(
        new StringReader(json),
        new OsmJson.Sink() {
          @Override
          public void element(Map<String, Object> e) {
            Object t = e.get("tags");
            if (!(t instanceof Map)) {
              return;
            }
            Map<String, Object> tags = (Map<String, Object>) t;
            String code = String.valueOf(tags.get("ISO3166-2")).toUpperCase(Locale.ROOT);
            Object name = tags.get("name");
            int level = level(tags.get("admin_level"));
            if (validCode(code) && level > 0) {
              out.add(new Area(code, name == null ? code : name.toString(), level));
            }
          }
        });
    return out;
  }

  private static int level(Object v) {
    try {
      return v == null ? 0 : Integer.parseInt(v.toString().trim());
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /**
   * Zones proposées : la plus petite zone codée qui contient la position (« ici ») et les autres
   * zones de même niveau de la zone codée qui la contient (« région »). JSON pour la page.
   */
  static String near(double lat, double lon, Set<String> have) throws Exception {
    List<Area> found = areas(Overpass.post(areasQuery(lat, lon), SMALL_READ_MS).body);
    if (found.isEmpty()) {
      throw new IOException(
          I18n.t(
              "aucune zone codée (ISO 3166-2) à cet endroit dans OpenStreetMap",
              "no coded area (ISO 3166-2) at this place in OpenStreetMap"));
    }
    Area here = found.get(0);
    Area region = null;
    for (Area a : found) {
      here = a.level > here.level ? a : here;
    }
    for (Area a : found) {
      if (a.level < here.level && (region == null || a.level > region.level)) {
        region = a;
      }
    }
    List<Area> items = new ArrayList<Area>();
    if (region != null) {
      items.addAll(areas(Overpass.post(subsQuery(region.code, here.level), SMALL_READ_MS).body));
    }
    return proposal(here, region, items, have);
  }

  static String proposal(Area here, Area region, List<Area> items, Set<String> have) {
    Map<String, Area> byName = new TreeMap<String, Area>();
    byName.put(here.name + here.code, here);
    for (Area a : items) {
      byName.put(a.name + a.code, a);
    }
    StringBuilder b = new StringBuilder("{\"here\":").append(BikeState.q(here.code));
    b.append(",\"region\":").append(BikeState.q(region == null ? "" : region.name));
    b.append(",\"items\":[");
    String sep = "";
    for (Area a : byName.values()) {
      b.append(sep).append("{\"code\":").append(BikeState.q(a.code));
      b.append(",\"name\":").append(BikeState.q(a.name));
      b.append(",\"have\":").append(have.contains(a.code)).append('}');
      sep = ",";
    }
    return b.append("]}").toString();
  }
}
