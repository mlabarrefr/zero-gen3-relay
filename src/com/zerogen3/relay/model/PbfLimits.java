package com.zerogen3.relay.model;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Limites de vitesse d'un extrait OSM .pbf (Geofabrik, 0.9.37), en deux passages pour borner la
 * mémoire : 1. voies routières avec une limite chiffrée et leurs points ; 2. coordonnées de ces
 * seuls points. Mêmes voies que la requête Overpass des zones. Java pur.
 */
public final class PbfLimits {
  /** Voies carrossables retenues (même liste que la requête Overpass). */
  public static final String ROADS =
      "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street"
          + "|service|road)(_link)?$";

  static final Pattern ROAD = Pattern.compile(ROADS);
  static final int NONE = Integer.MIN_VALUE;
  static final double NANO = 1e-9;
  static final double E6 = 1e6;

  private PbfLimits() {}

  /** Suivi : passage (1 ou 2), octets lus ; annulation. */
  public interface Steps {
    /** Avancement du passage. */
    void step(int pass, long bytes);

    /** Vrai pour abandonner. */
    boolean cancelled();
  }

  /** Lit le fichier et construit la zone ; date : celle des données (sinon maintenant). */
  public static LimitZone read(File f, String code, String name, final Steps st)
      throws IOException {
    PbfReader.Header h = PbfReader.header(f);
    final Ways ways = new Ways(st);
    PbfReader.each(f, ways, progress(st, 1));
    stopIfCancelled(st);
    final Nodes nodes = new Nodes(ways.needed(), h.sorted, st);
    PbfReader.each(f, nodes, progress(st, 2));
    stopIfCancelled(st);
    LimitZone.Builder b = new LimitZone.Builder();
    ways.build(b, nodes);
    long at = h.dataMs() > 0 ? h.dataMs() : System.currentTimeMillis();
    return LimitZone.of(b, code, name, at);
  }

  private static void stopIfCancelled(Steps st) throws IOException {
    if (st.cancelled()) {
      throw new IOException(Lang.tr("annulé", "cancelled"));
    }
  }

  private static PbfReader.Progress progress(final Steps st, final int pass) {
    return new PbfReader.Progress() {
      @Override
      public void at(long bytes) {
        st.step(pass, bytes);
      }
    };
  }

  /** Table des chaînes d'un bloc. */
  static String[] strings(Pb table) {
    java.util.List<String> l = new java.util.ArrayList<String>();
    while (table != null && table.more()) {
      int t = table.tag();
      if (t >>> 3 == 1) {
        l.add(table.text());
      } else {
        table.skip(t & 7);
      }
    }
    return l.toArray(new String[0]);
  }

  /** Passage 1 : voies retenues, limite et identifiants de leurs points. */
  static final class Ways implements PbfReader.Blocks {
    private final Steps st;
    private final LimitZone.IntList speeds = new LimitZone.IntList();
    private final LimitZone.IntList starts = new LimitZone.IntList();
    private long[] refs = new long[1024];
    private int count;

    Ways(Steps st) {
      this.st = st;
      starts.add(0);
    }

    @Override
    public boolean stop() {
      return st.cancelled();
    }

    @Override
    public void block(Pb blk) {
      Pb table = null;
      java.util.List<Pb> groups = new java.util.ArrayList<Pb>();
      while (blk.more()) {
        int t = blk.tag();
        if (t >>> 3 == 1) {
          table = blk.sub();
        } else if (t >>> 3 == 2) {
          groups.add(blk.sub());
        } else {
          blk.skip(t & 7);
        }
      }
      String[] s = null;
      for (Pb g : groups) {
        s = group(s, g, table);
      }
    }

    private String[] group(String[] known, Pb g, Pb table) {
      String[] s = known;
      while (g.more()) {
        int t = g.tag();
        if (t >>> 3 != 3) {
          g.skip(t & 7);
          continue;
        }
        if (s == null) {
          s = strings(table);
        }
        way(s, g.sub());
      }
      return s;
    }

    private void way(String[] s, Pb w) {
      Pb keys = null;
      Pb vals = null;
      Pb rf = null;
      while (w.more()) {
        int t = w.tag();
        int field = t >>> 3;
        if (field == 2) {
          keys = w.sub();
        } else if (field == 3) {
          vals = w.sub();
        } else if (field == 8) {
          rf = w.sub();
        } else {
          w.skip(t & 7);
        }
      }
      int v = keys == null || vals == null || rf == null ? 0 : limit(s, keys, vals);
      if (v > 0) {
        keep(v, rf);
      }
    }

    /** Limite chiffrée d'une voie retenue, 0 sinon. */
    private static int limit(String[] s, Pb keys, Pb vals) {
      String hw = null;
      String ms = null;
      while (keys.more() && vals.more()) {
        String k = s[(int) keys.varint()];
        String v = s[(int) vals.varint()];
        if ("highway".equals(k)) {
          hw = v;
        } else if ("maxspeed".equals(k)) {
          ms = v;
        }
      }
      if (hw == null || ms == null || !ROAD.matcher(hw).matches()) {
        return 0;
      }
      int v = SpeedLimit.parse(ms);
      return v > 0 && v <= 255 ? v : 0;
    }

    private void keep(int v, Pb rf) {
      long id = 0;
      while (rf.more()) {
        id += rf.sint();
        if (count == refs.length) {
          refs = Arrays.copyOf(refs, count * 2);
        }
        refs[count++] = id;
      }
      speeds.add(v);
      starts.add(count);
    }

    /** Identifiants des points utiles, triés, sans doublon. */
    long[] needed() {
      long[] n = Arrays.copyOf(refs, count);
      Arrays.sort(n);
      int u = 0;
      for (long id : n) {
        if (u == 0 || id != n[u - 1]) {
          n[u++] = id;
        }
      }
      return Arrays.copyOf(n, u);
    }

    /** Tronçons avec leurs coordonnées (points absents du fichier ignorés). */
    void build(LimitZone.Builder b, Nodes nodes) {
      int[] sp = speeds.toArray();
      int[] st0 = starts.toArray();
      for (int w = 0; w < sp.length; w++) {
        LimitZone.IntList pts = new LimitZone.IntList();
        for (int r = st0[w]; r < st0[w + 1]; r++) {
          nodes.point(refs[r], pts);
        }
        b.addWay(sp[w], pts);
      }
    }
  }

  /** Passage 2 : coordonnées des seuls points utiles. */
  static final class Nodes implements PbfReader.Blocks {
    private final long[] need;
    private final int[] lat;
    private final int[] lon;
    private final boolean sorted;
    private final Steps st;
    private boolean seenNodes;
    private boolean done;

    Nodes(long[] need, boolean sorted, Steps st) {
      this.need = need.clone();
      this.lat = new int[need.length];
      this.lon = new int[need.length];
      Arrays.fill(lat, NONE);
      this.sorted = sorted;
      this.st = st;
    }

    @Override
    public boolean stop() {
      return done || st.cancelled();
    }

    @Override
    public void block(Pb blk) {
      Block b = new Block();
      java.util.List<Pb> groups = new java.util.ArrayList<Pb>();
      while (blk.more()) {
        int t = blk.tag();
        int field = t >>> 3;
        if (field == 2) {
          groups.add(blk.sub());
        } else if (field == 17 || field == 19 || field == 20) {
          b.set(field, blk.varint());
        } else {
          blk.skip(t & 7);
        }
      }
      for (Pb g : groups) {
        group(g, b);
      }
    }

    private void group(Pb g, Block b) {
      while (g.more()) {
        int t = g.tag();
        int field = t >>> 3;
        if (field == 2) {
          seenNodes = true;
          dense(g.sub(), b);
        } else if (field == 1) {
          seenNodes = true;
          node(g.sub(), b);
        } else {
          // fichier trié : les voies suivent les points, inutile de lire la suite
          done |= field == 3 && sorted && seenNodes;
          g.skip(t & 7);
        }
      }
    }

    private void dense(Pb d, Block b) {
      Pb ids = null;
      Pb la = null;
      Pb lo = null;
      while (d.more()) {
        int t = d.tag();
        int field = t >>> 3;
        if (field == 1) {
          ids = d.sub();
        } else if (field == 8) {
          la = d.sub();
        } else if (field == 9) {
          lo = d.sub();
        } else {
          d.skip(t & 7);
        }
      }
      long id = 0;
      long a = 0;
      long o = 0;
      while (ids != null && la != null && lo != null && ids.more()) {
        id += ids.sint();
        a += la.sint();
        o += lo.sint();
        found(id, b.e6(a, b.latOff), b.e6(o, b.lonOff));
      }
    }

    private void node(Pb n, Block b) {
      long id = 0;
      long a = 0;
      long o = 0;
      while (n.more()) {
        int t = n.tag();
        int field = t >>> 3;
        if (field == 1) {
          id = n.sint();
        } else if (field == 8) {
          a = n.sint();
        } else if (field == 9) {
          o = n.sint();
        } else {
          n.skip(t & 7);
        }
      }
      found(id, b.e6(a, b.latOff), b.e6(o, b.lonOff));
    }

    private void found(long id, int la, int lo) {
      int k = Arrays.binarySearch(need, id);
      if (k >= 0) {
        lat[k] = la;
        lon[k] = lo;
      }
    }

    /** Ajoute le point s'il a été trouvé. */
    void point(long id, LimitZone.IntList pts) {
      int k = Arrays.binarySearch(need, id);
      if (k >= 0 && lat[k] != NONE) {
        pts.add(lat[k]);
        pts.add(lon[k]);
      }
    }
  }

  /** Échelle des coordonnées d'un bloc (granularité en nanodegrés, décalages). */
  static final class Block {
    long gran = 100;
    long latOff;
    long lonOff;

    void set(int field, long v) {
      if (field == 17) {
        gran = v;
      } else if (field == 19) {
        latOff = v;
      } else {
        lonOff = v;
      }
    }

    /** Coordonnée en millionièmes de degré. */
    int e6(long v, long off) {
      return (int) Math.round((off + gran * v) * NANO * E6);
    }
  }
}
