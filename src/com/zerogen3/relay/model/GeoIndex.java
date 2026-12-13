package com.zerogen3.relay.model;

import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.Map;

/**
 * Index des extraits Geofabrik (index-v1.json, 0.9.37) lu au fil de l'eau : plus petite région
 * dont le contour contient la position. Java pur.
 */
public final class GeoIndex {
  /** Adresse de l'index (contours compris). */
  public static final String URL = "https://download.geofabrik.de/index-v1.json";

  /** Seules adresses de téléchargement acceptées. */
  public static final String HOST = "https://download.geofabrik.de/";

  private GeoIndex() {}

  /** Région trouvée : identifiant, nom, adresse du fichier .osm.pbf. */
  public static final class Region {
    /** Identifiant Geofabrik (« aquitaine »). */
    public final String id;

    /** Nom affiché. */
    public final String name;

    /** Adresse du fichier .osm.pbf. */
    public final String url;

    final double area;

    Region(String id, String name, String url, double area) {
      this.id = id;
      this.name = name;
      this.url = url;
      this.area = area;
    }
  }

  /** Adresse acceptée pour un téléchargement : fichier .osm.pbf sur le site de Geofabrik. */
  public static boolean validUrl(String u) {
    return u != null
        && u.startsWith(HOST)
        && u.endsWith("-latest.osm.pbf")
        && !u.contains("..")
        && u.matches("^https://download\\.geofabrik\\.de/[a-z0-9/_-]+-latest\\.osm\\.pbf$");
  }

  /** Plus petite région contenant (lat, lon), null si aucune. */
  public static Region find(Reader in, final double lat, final double lon) throws IOException {
    final Region[] best = {null};
    OsmJson.read(
        in,
        "features",
        new OsmJson.Sink() {
          @Override
          public void element(Map<String, Object> f) {
            Region r = region(f, lat, lon);
            if (r != null && (best[0] == null || r.area < best[0].area)) {
              best[0] = r;
            }
          }
        });
    return best[0];
  }

  private static Region region(Map<String, Object> f, double lat, double lon) {
    Map<?, ?> props = map(f.get("properties"));
    Map<?, ?> urls = map(props.get("urls"));
    Object id = props.get("id");
    Object name = props.get("name");
    Object pbf = urls.get("pbf");
    if (!(id instanceof String) || !(pbf instanceof String) || !validUrl((String) pbf)) {
      return null;
    }
    double area = Geom.containsArea(map(f.get("geometry")), lat, lon);
    if (area < 0) {
      return null;
    }
    String n = name instanceof String ? (String) name : (String) id;
    return new Region((String) id, n, (String) pbf, area);
  }

  static Map<?, ?> map(Object o) {
    return o instanceof Map ? (Map<?, ?>) o : java.util.Collections.emptyMap();
  }

  /** Contours GeoJSON (Polygon, MultiPolygon ; coordonnées [lon, lat]). */
  static final class Geom {
    private Geom() {}

    /** Surface du cadre si le point est dans le contour, -1 sinon. */
    static double containsArea(Map<?, ?> g, double lat, double lon) {
      Object c = g.get("coordinates");
      if (!(c instanceof List)) {
        return -1;
      }
      List<?> polys = "Polygon".equals(g.get("type")) ? java.util.Collections.singletonList(c)
          : "MultiPolygon".equals(g.get("type")) ? (List<?>) c : java.util.Collections.emptyList();
      double[] box = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
      boolean in = false;
      for (Object p : polys) {
        in |= polygon(box, p, lat, lon);
      }
      return in ? (box[2] - box[0]) * (box[3] - box[1]) : -1;
    }

    /** Point dans le polygone (contour extérieur, hors trous) ; étend le cadre. */
    private static boolean polygon(double[] box, Object p, double lat, double lon) {
      if (!(p instanceof List) || ((List<?>) p).isEmpty()) {
        return false;
      }
      List<?> rings = (List<?>) p;
      boolean in = ring(box, rings.get(0), lat, lon);
      for (int i = 1; in && i < rings.size(); i++) {
        in = !ring(new double[4], rings.get(i), lat, lon);
      }
      return in;
    }

    /** Lancer de rayon ; box (facultatif) reçoit le cadre du contour. */
    private static boolean ring(double[] box, Object r, double lat, double lon) {
      if (!(r instanceof List)) {
        return false;
      }
      List<?> pts = (List<?>) r;
      boolean in = false;
      double[] prev = xy(pts.isEmpty() ? null : pts.get(pts.size() - 1));
      for (Object o : pts) {
        double[] cur = xy(o);
        if (cur.length < 2 || prev.length < 2) {
          prev = cur;
          continue;
        }
        grow(box, cur[0], cur[1]);
        if ((cur[1] > lat) != (prev[1] > lat)
            && lon < (prev[0] - cur[0]) * (lat - cur[1]) / (prev[1] - cur[1]) + cur[0]) {
          in = !in;
        }
        prev = cur;
      }
      return in;
    }

    private static void grow(double[] box, double x, double y) {
      box[0] = Math.min(box[0], x);
      box[1] = Math.min(box[1], y);
      box[2] = Math.max(box[2], x);
      box[3] = Math.max(box[3], y);
    }

    /** [lon, lat] d'un point GeoJSON, tableau vide si invalide. */
    private static double[] xy(Object o) {
      if (!(o instanceof List) || ((List<?>) o).size() < 2) {
        return new double[0];
      }
      Object x = ((List<?>) o).get(0);
      Object y = ((List<?>) o).get(1);
      return x instanceof Double && y instanceof Double
          ? new double[] {(Double) x, (Double) y}
          : new double[0];
    }
  }
}
