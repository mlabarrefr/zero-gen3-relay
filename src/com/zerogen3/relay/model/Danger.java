package com.zerogen3.relay.model;

import java.nio.charset.Charset;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Zones de danger : partie Java pure (lecture du fichier national des radars, catégories de voie,
 * test de zone). Aucune position précise n'est jamais affichée : seulement « dans une zone » ou
 * non.
 */
public final class Danger {
  private Danger() {}

  /** Point source d'une zone. vma = vitesse du radar en km/h, -1 si inconnue (« NA »). */
  public static final class Pt {
    public final double lat, lon;
    public final int vma;
    public final int kind;

    public Pt(double lat, double lon, int vma, int kind) {
      this.lat = lat;
      this.lon = lon;
      this.vma = vma;
      this.kind = kind;
    }
  }

  public static final int K_RADAR = 0, K_PN = 1, K_HAZARD = 2, K_OSM_CAM = 3;

  /** Catégories de voie : 0 = 130/110, 1 = 90/80, 2 = 70/50, 3 = moins de 50. */
  public static final int[] DEFAULT_LEN = {4000, 2000, 500, 250};

  public static final int[] LEN_CHOICES = {4000, 3000, 2000, 1000, 500, 250};

  public static int category(int kmh) {
    if (kmh >= 100) {
      return 0;
    }
    if (kmh >= 75) {
      return 1;
    }
    if (kmh >= 45) {
      return 2;
    }
    return 3;
  }

  /**
   * Catégorie d'un point : sa vitesse si connue, sinon celle de la route (OpenStreetMap), sinon
   * 70/50.
   */
  public static int categoryOf(Pt p, int roadKmh) {
    if (p.vma > 0) {
      return category(p.vma);
    }
    if (roadKmh > 0) {
      return category(roadKmh);
    }
    return 2;
  }

  /**
   * Vrai si la position est à moins de la longueur de zone d'un des points (dans les deux sens).
   */
  public static boolean inZone(List<Pt> pts, double lat, double lon, int roadKmh, int[] len) {
    if (pts == null) {
      return false;
    }
    double maxDeg = 4100 / 110540.0; // préfiltre : 4 km max en latitude
    for (Pt p : pts) {
      if (Math.abs(p.lat - lat) > maxDeg) {
        continue;
      }
      int l = len[categoryOf(p, roadKmh)];
      if (SpeedLimit.dist(lat, lon, p.lat, p.lon) <= l) {
        return true;
      }
    }
    return false;
  }

  /** Résultat de lecture du fichier national. */
  public static final class Parsed {
    public final List<Pt> pts;
    public final int skipped, noVma;

    Parsed(List<Pt> pts, int skipped, int noVma) {
      this.pts = pts;
      this.skipped = skipped;
      this.noVma = noVma;
    }
  }

  /**
   * Lit le CSV « Liste des radars fixes en France » (data.gouv.fr) : Latin-1 ou UTF-8, séparateur «
   * ; » ou « , », colonnes repérées par leur nom (latitude, longitude, VMA), espaces et accents
   * tolérés.
   *
   * @throws IllegalArgumentException si les colonnes de position manquent ou si aucune ligne n'est
   *     lisible
   */
  public static Parsed parseRadarCsv(byte[] data) {
    String t = decode(data);
    String[] lines = t.split("\r?\n");
    if (lines.length < 2) {
      throw new IllegalArgumentException("fichier vide");
    }
    String head = lines[0];
    char sep = count(head, ';') >= count(head, ',') ? ';' : ',';
    String[] cols = head.split(java.util.regex.Pattern.quote(String.valueOf(sep)), -1);
    int iLat = -1, iLon = -1, iVma = -1;
    for (int i = 0; i < cols.length; i++) {
      String c = norm(cols[i]);
      if (iLat < 0 && c.startsWith("lat")) {
        iLat = i;
      } else if (iLon < 0 && (c.startsWith("lon") || c.startsWith("lng"))) {
        iLon = i;
      } else if (iVma < 0 && (c.equals("vma") || c.contains("vitesse"))) {
        iVma = i;
      }
    }
    if (iLat < 0 || iLon < 0) {
      throw new IllegalArgumentException("colonnes Latitude / Longitude introuvables");
    }
    List<Pt> pts = new ArrayList<Pt>();
    int skipped = 0, noVma = 0;
    for (int k = 1; k < lines.length; k++) {
      if (lines[k].trim().isEmpty()) {
        continue;
      }
      String[] f = lines[k].split(java.util.regex.Pattern.quote(String.valueOf(sep)), -1);
      try {
        double la = Double.parseDouble(f[iLat].trim().replace(',', '.'));
        double lo = Double.parseDouble(f[iLon].trim().replace(',', '.'));
        if (Math.abs(la) > 90 || Math.abs(lo) > 180 || (la == 0 && lo == 0)) {
          skipped++;
          continue;
        }
        int v = -1;
        if (iVma >= 0 && iVma < f.length) {
          try {
            v = Integer.parseInt(f[iVma].trim());
          } catch (NumberFormatException e) {
            v = -1;
          }
        }
        if (v <= 0) {
          v = -1;
          noVma++;
        }
        pts.add(new Pt(la, lo, v, K_RADAR));
      } catch (RuntimeException e) {
        skipped++;
      }
    }
    if (pts.isEmpty()) {
      throw new IllegalArgumentException("aucun radar lisible");
    }
    return new Parsed(pts, skipped, noVma);
  }

  static String decode(byte[] d) {
    int off =
        d.length >= 3 && (d[0] & 0xFF) == 0xEF && (d[1] & 0xFF) == 0xBB && (d[2] & 0xFF) == 0xBF
            ? 3
            : 0;
    try {
      java.nio.charset.CharsetDecoder dec = Charset.forName("UTF-8").newDecoder();
      return dec.decode(java.nio.ByteBuffer.wrap(d, off, d.length - off)).toString();
    } catch (java.nio.charset.CharacterCodingException e) {
      return new String(d, off, d.length - off, Charset.forName("ISO-8859-1"));
    }
  }

  static String norm(String s) {
    String n = Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
    return n.replaceAll("\\p{M}", "").replaceAll("[^a-z0-9 ]", "").trim();
  }

  private static int count(String s, char c) {
    int n = 0;
    for (int i = 0; i < s.length(); i++) {
      if (s.charAt(i) == c) {
        n++;
      }
    }
    return n;
  }

  /**
   * Requête Overpass : passages à niveau, dangers signalés et (au choix) radars OSM, dans un rayon
   * donné.
   */
  public static String overpassQuery(
      double lat, double lon, int radiusM, boolean pn, boolean hazard, boolean cams) {
    StringBuilder q = new StringBuilder("[out:json][timeout:15];(");
    String around = String.format(Locale.US, "(around:%d,%.6f,%.6f)", radiusM, lat, lon);
    if (pn) {
      q.append("node").append(around).append("[railway=level_crossing];");
    }
    if (hazard) {
      q.append("node").append(around).append("[hazard];");
    }
    if (cams) {
      q.append("node").append(around).append("[highway=speed_camera];");
    }
    return q.append(");out;").toString(); // les nœuds sortent avec lat / lon
  }

  /** Libellé affiché (iPhone et tableau de bord). */
  public static String label(boolean en) {
    return en ? "Danger zone" : "Zone de danger";
  }

  /** Longueur lisible : « 4 km », « 500 m ». */
  public static String lenLabel(int m) {
    return m >= 1000 ? (m / 1000) + " km" : m + " m";
  }
}
