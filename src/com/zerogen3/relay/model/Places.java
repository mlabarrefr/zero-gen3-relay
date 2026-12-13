package com.zerogen3.relay.model;

import java.io.IOException;
import java.io.Reader;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Recherche d'adresse (0.9.35) : rayon autour de la position, tri par distance, lecture de la
 * réponse Nominatim et réponse JSON de la page. Java pur.
 */
public final class Places {
  /** Rayon de la première recherche (km). */
  public static final int NEAR_KM = 100;

  /** Adresses montrées au plus. */
  public static final int MAX = 5;

  /** Adresses demandées à un service avant le tri (une partie peut être hors du rayon). */
  public static final int FETCH = 20;

  static final double KM_LAT = 110.574;
  static final double KM_LON = 111.320;
  static final double MIN_COS = 0.01;
  static final String NOMINATIM = "https://nominatim.openstreetmap.org/search?format=jsonv2";

  private Places() {}

  /** Une adresse trouvée ; km = distance à la position, -1 si inconnue. */
  public static final class Place {
    private final String label;
    private final double lat;
    private final double lon;
    private final double km;

    /** Adresse sans distance. */
    public Place(String label, double lat, double lon) {
      this(label, lat, lon, -1);
    }

    Place(String label, double lat, double lon, double km) {
      this.label = label;
      this.lat = lat;
      this.lon = lon;
      this.km = km;
    }

    /** Libellé. */
    public String label() {
      return label;
    }

    /** Distance (km), -1 si inconnue. */
    public double km() {
      return km;
    }
  }

  /** Cadre {sud, ouest, nord, est} de km autour de la position. */
  public static double[] box(double lat, double lon, int km) {
    double latSpan = km / KM_LAT;
    double lonSpan = km / (KM_LON * Math.max(MIN_COS, Math.cos(Math.toRadians(lat))));
    return new double[] {
      Math.max(-90, lat - latSpan), Math.max(-180, lon - lonSpan),
      Math.min(90, lat + latSpan), Math.min(180, lon + lonSpan)
    };
  }

  /**
   * Adresses à moins de km de pos (km 0 : sans limite), de la plus proche à la plus lointaine, MAX
   * au plus. Sans position : ordre du service, sans distance.
   */
  public static List<Place> near(List<Place> in, double[] pos, int km) {
    List<Place> out = new ArrayList<Place>();
    for (Place p : in) {
      if (pos == null) {
        out.add(p);
        continue;
      }
      double d = SpeedLimit.dist(pos[0], pos[1], p.lat, p.lon) / 1000.0;
      if (km <= 0 || d <= km) {
        out.add(new Place(p.label, p.lat, p.lon, d));
      }
    }
    if (pos != null) {
      Collections.sort(out, new ByKm());
    }
    return out.size() > MAX ? new ArrayList<Place>(out.subList(0, MAX)) : out;
  }

  /** Tri par distance croissante. */
  static final class ByKm implements Comparator<Place>, java.io.Serializable {
    private static final long serialVersionUID = 1L;

    @Override
    public int compare(Place a, Place b) {
      return Double.compare(a.km, b.km);
    }
  }

  /** Adresse de recherche Nominatim, bornée au cadre s'il y en a un (sinon sans limite). */
  public static String nominatimUrl(String q, double[] box, String lang) {
    StringBuilder u = new StringBuilder(NOMINATIM);
    u.append("&limit=").append(FETCH).append("&accept-language=").append(lang);
    u.append("&q=").append(enc(q));
    if (box != null) {
      u.append(String.format(Locale.US, "&viewbox=%.5f,%.5f,%.5f,%.5f&bounded=1",
          box[1], box[2], box[3], box[0]));
    }
    return u.toString();
  }

  private static String enc(String s) {
    try {
      return URLEncoder.encode(s, "UTF-8");
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Adresses d'une réponse Nominatim (jsonv2) ; les entrées incomplètes sont ignorées. */
  public static List<Place> fromNominatim(Reader in) throws IOException {
    Object v = OsmJson.parse(in);
    if (!(v instanceof List)) {
      throw new IOException("réponse inattendue");
    }
    List<Place> out = new ArrayList<Place>();
    for (Object o : (List<?>) v) {
      if (o instanceof Map) {
        Place p = place((Map<?, ?>) o);
        if (p != null) {
          out.add(p);
        }
      }
    }
    return out;
  }

  private static Place place(Map<?, ?> m) {
    Object name = m.get("display_name");
    try {
      double lat = Double.parseDouble(String.valueOf(m.get("lat")));
      double lon = Double.parseDouble(String.valueOf(m.get("lon")));
      return name instanceof String ? new Place((String) name, lat, lon) : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /**
   * Réponse de /api/geocode : {"source", "nearKm" (0 : sans limite), "items":[{label, lat, lon,
   * km (-1 : inconnue)}]}.
   */
  public static String json(List<Place> list, String source, int nearKm) {
    StringBuilder sb = new StringBuilder("{\"source\":").append(BikeState.q(source));
    sb.append(",\"nearKm\":").append(nearKm).append(",\"items\":[");
    for (int i = 0; i < list.size(); i++) {
      Place p = list.get(i);
      sb.append(i > 0 ? ",{" : "{").append("\"label\":").append(BikeState.q(p.label));
      sb.append(String.format(Locale.US, ",\"lat\":%.6f,\"lon\":%.6f,\"km\":%d}",
          p.lat, p.lon, p.km < 0 ? -1 : Math.round(p.km)));
    }
    return sb.append("]}").toString();
  }
}
