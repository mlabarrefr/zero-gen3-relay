package com.zerogen3.relay.model;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Zone hors ligne de limites de vitesse (0.9.33) : tronçons avec une limite chiffrée, index par
 * cases de 0,01° (environ 1 km), fichier compact compressé. Recherche : tronçon le plus proche à 30
 * m ou moins. Java pur.
 */
public final class LimitZone {
  static final int MAGIC = 0x5A474C31; // « ZGL1 »
  static final double CELL = 0.01;
  static final double E6 = 1e6;

  /** Distance maximale entre la position et le tronçon retenu. */
  public static final double NEAR_M = 30;

  /** Code ISO 3166-2 de la zone (« FR-33 »). */
  public final String code;

  /** Nom de la zone (« Gironde »). */
  public final String name;

  /** Date du téléchargement (ms). */
  public final long at;

  private final byte[] kmh;
  private final int[] start;
  private final int[] coords;
  private final Map<Long, int[]> grid;

  private LimitZone(String code, String name, byte[] kmh, int[] start, int[] coords, long at) {
    this.code = code;
    this.name = name;
    this.at = at;
    this.kmh = kmh.clone();
    this.start = start.clone();
    this.coords = coords.clone();
    this.grid = index();
  }

  /** Nombre de tronçons. */
  public int ways() {
    return kmh.length;
  }

  /** Construit la zone à partir d'une réponse Overpass (« out tags geom »), lue au fil de l'eau. */
  public static LimitZone fromOverpass(Reader in, String code, String name, long at)
      throws IOException {
    final Builder b = new Builder();
    OsmJson.read(
        in,
        new OsmJson.Sink() {
          @Override
          public void element(Map<String, Object> e) {
            b.add(e);
          }
        });
    return new LimitZone(code, name, b.kmh(), b.start(), b.coords(), at);
  }

  /** Construit la zone à partir de tronçons déjà lus (extrait .pbf, 0.9.37). */
  static LimitZone of(Builder b, String code, String name, long at) {
    return new LimitZone(code, name, b.kmh(), b.start(), b.coords(), at);
  }

  /** Écrit le fichier compact (compressé). */
  public void write(OutputStream out) throws IOException {
    try (DataOutputStream d = new DataOutputStream(new GZIPOutputStream(out))) {
      body(d);
    }
  }

  private void body(DataOutputStream d) throws IOException {
    d.writeInt(MAGIC);
    d.writeUTF(code);
    d.writeUTF(name);
    d.writeLong(at);
    d.writeInt(kmh.length);
    d.writeInt(coords.length);
    d.write(kmh);
    for (int s : start) {
      d.writeInt(s);
    }
    for (int c : coords) {
      d.writeInt(c);
    }
  }

  /** Relit un fichier compact ; erreur si le format ou le contenu est faux. */
  public static LimitZone read(InputStream in) throws IOException {
    try (DataInputStream d = new DataInputStream(new GZIPInputStream(in))) {
      if (d.readInt() != MAGIC) {
        throw new IOException(Lang.tr("fichier de zone inconnu", "unknown zone file"));
      }
      final String code = d.readUTF();
      final String name = d.readUTF();
      final long at = d.readLong();
      int n = d.readInt();
      int nc = d.readInt();
      if (n < 0 || nc < 0 || nc % 2 != 0 || n > 10_000_000 || nc > 100_000_000) {
        throw new IOException(Lang.tr("fichier de zone abîmé", "damaged zone file"));
      }
      byte[] kmh = new byte[n];
      d.readFully(kmh);
      int[] start = ints(d, n + 1);
      int[] coords = ints(d, nc);
      if (start[0] != 0 || start[n] != nc / 2) {
        throw new IOException(Lang.tr("fichier de zone abîmé", "damaged zone file"));
      }
      return new LimitZone(code, name, kmh, start, coords, at);
    }
  }

  private static int[] ints(DataInputStream d, int n) throws IOException {
    int[] v = new int[n];
    for (int i = 0; i < n; i++) {
      v[i] = d.readInt();
    }
    return v;
  }

  /** Limite (km/h) du tronçon le plus proche à 30 m ou moins ; 0 si aucun. */
  public int lookup(double lat, double lon) {
    long cy = (long) Math.floor(lat / CELL);
    long cx = (long) Math.floor(lon / CELL);
    double[] best = {NEAR_M, 0};
    for (long y = cy - 1; y <= cy + 1; y++) {
      for (long x = cx - 1; x <= cx + 1; x++) {
        scan(best, grid.get(key(y, x)), lat, lon);
      }
    }
    return (int) best[1];
  }

  /** Tronçons d'une case : best = {distance, limite} du plus proche trouvé. */
  private void scan(double[] best, int[] ids, double lat, double lon) {
    for (int i = 0; ids != null && i < ids.length; i++) {
      double d = distance(ids[i], lat, lon);
      if (d <= best[0]) {
        best[0] = d;
        best[1] = kmh[ids[i]] & 0xFF;
      }
    }
  }

  private double distance(int w, double lat, double lon) {
    double best = Double.MAX_VALUE;
    int a = start[w];
    int z = start[w + 1];
    for (int p = a; p < z; p++) {
      int q = p + 1 < z ? p + 1 : p;
      double d =
          Geo.segDist(
              lat,
              lon,
              coords[2 * p] / E6,
              coords[2 * p + 1] / E6,
              coords[2 * q] / E6,
              coords[2 * q + 1] / E6);
      best = Math.min(best, d);
    }
    return best;
  }

  private static long key(long y, long x) {
    return (y << 32) ^ (x & 0xFFFFFFFFL);
  }

  /** Chaque tronçon est rangé dans les cases que couvrent ses segments. */
  private Map<Long, int[]> index() {
    Map<Long, IntList> cells = new HashMap<Long, IntList>();
    for (int w = 0; w < kmh.length; w++) {
      for (int p = start[w]; p < start[w + 1]; p++) {
        int q = p + 1 < start[w + 1] ? p + 1 : p;
        long y0 = cell(Math.min(coords[2 * p], coords[2 * q]));
        long y1 = cell(Math.max(coords[2 * p], coords[2 * q]));
        long x0 = cell(Math.min(coords[2 * p + 1], coords[2 * q + 1]));
        long x1 = cell(Math.max(coords[2 * p + 1], coords[2 * q + 1]));
        for (long y = y0; y <= y1; y++) {
          for (long x = x0; x <= x1; x++) {
            Long k = key(y, x);
            IntList l = cells.get(k);
            if (l == null) {
              l = new IntList();
              cells.put(k, l);
            }
            l.addOnce(w);
          }
        }
      }
    }
    Map<Long, int[]> out = new HashMap<Long, int[]>();
    for (Map.Entry<Long, IntList> e : cells.entrySet()) {
      out.put(e.getKey(), e.getValue().toArray());
    }
    return out;
  }

  private static long cell(int e6) {
    return (long) Math.floor(e6 / E6 / CELL);
  }

  /** Liste d'entiers sans doublon consécutif. */
  static final class IntList {
    private int[] items = new int[4];
    private int count;

    void addOnce(int v) {
      if (count == 0 || items[count - 1] != v) {
        add(v);
      }
    }

    void add(int v) {
      if (count == items.length) {
        items = java.util.Arrays.copyOf(items, count * 2);
      }
      items[count++] = v;
    }

    int size() {
      return count;
    }

    int[] toArray() {
      return java.util.Arrays.copyOf(items, count);
    }
  }

  /** Accumule les tronçons lus dans la réponse Overpass. */
  static final class Builder {
    private final IntList speeds = new IntList();
    private final IntList starts = new IntList();
    private final IntList pts = new IntList();

    Builder() {
      starts.add(0);
    }

    @SuppressWarnings("unchecked")
    void add(Map<String, Object> e) {
      Object t = e.get("tags");
      Object g = e.get("geometry");
      if (!(t instanceof Map) || !(g instanceof List)) {
        return;
      }
      Object ms = ((Map<String, Object>) t).get("maxspeed");
      int v = SpeedLimit.parse(ms instanceof String ? (String) ms : null);
      if (v <= 0 || v > 255) {
        return; // pas de limite chiffrée : rien de déduit (« - » sur le tableau de bord)
      }
      int before = pts.size();
      for (Object o : (List<Object>) g) {
        point(o);
      }
      if (pts.size() == before) {
        return;
      }
      speeds.add(v);
      starts.add(pts.size() / 2);
    }

    /** Tronçon lu dans un extrait .pbf : limite et points (lat, lon en millionièmes). */
    void addWay(int v, IntList latLon) {
      if (v <= 0 || v > 255 || latLon.size() == 0) {
        return;
      }
      int[] p = latLon.toArray();
      for (int x : p) {
        pts.add(x);
      }
      speeds.add(v);
      starts.add(pts.size() / 2);
    }

    @SuppressWarnings("unchecked")
    private void point(Object o) {
      if (!(o instanceof Map)) {
        return;
      }
      Object la = ((Map<String, Object>) o).get("lat");
      Object lo = ((Map<String, Object>) o).get("lon");
      if (la instanceof Double && lo instanceof Double) {
        pts.add((int) Math.round((Double) la * E6));
        pts.add((int) Math.round((Double) lo * E6));
      }
    }

    byte[] kmh() {
      int[] s = speeds.toArray();
      byte[] b = new byte[s.length];
      for (int i = 0; i < s.length; i++) {
        b[i] = (byte) s[i];
      }
      return b;
    }

    int[] start() {
      return starts.toArray();
    }

    int[] coords() {
      return pts.toArray();
    }
  }
}
