import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.PbfLimits;
import com.zerogen3.relay.model.PbfReader;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.Deflater;

/** Extraits OSM .pbf (0.9.37) : fichier fabriqué par le test, valeurs attendues connues. */
public class PbfTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }

  // ---- écriture protobuf minimale ----
  static void varint(ByteArrayOutputStream o, long v) { while ((v & ~0x7fL) != 0) { o.write((int) ((v & 0x7f) | 0x80)); v >>>= 7; } o.write((int) v); }
  static void key(ByteArrayOutputStream o, int f, int w) { varint(o, ((long) f << 3) | w); }
  static void bytes(ByteArrayOutputStream o, int f, byte[] b) { key(o, f, 2); varint(o, b.length); o.write(b, 0, b.length); }
  static void str(ByteArrayOutputStream o, int f, String s) { bytes(o, f, s.getBytes(StandardCharsets.UTF_8)); }
  static void num(ByteArrayOutputStream o, int f, long v) { key(o, f, 0); varint(o, v); }
  static long zz(long v) { return (v << 1) ^ (v >> 63); }
  static byte[] packed(long[] v, boolean sint, boolean delta) { ByteArrayOutputStream o = new ByteArrayOutputStream(); long prev = 0; for (long x : v) { long d = delta ? x - prev : x; prev = x; varint(o, sint ? zz(d) : d); } return o.toByteArray(); }

  static void blob(ByteArrayOutputStream file, String type, byte[] raw, boolean zlib) throws IOException {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    if (zlib) { Deflater d = new Deflater(); d.setInput(raw); d.finish(); byte[] buf = new byte[raw.length + 64]; int n = d.deflate(buf); d.end(); num(b, 2, raw.length); bytes(b, 3, Arrays.copyOf(buf, n)); }
    else bytes(b, 1, raw);
    ByteArrayOutputStream h = new ByteArrayOutputStream(); str(h, 1, type); num(h, 3, b.size());
    new DataOutputStream(file).writeInt(h.size()); h.writeTo(file); b.writeTo(file);
  }
  static byte[] header(String required2, String url, long ts) {
    ByteArrayOutputStream h = new ByteArrayOutputStream(); str(h, 4, "OsmSchema-V0.6"); str(h, 4, required2); str(h, 5, "Sort.Type_then_ID");
    if (url != null) { num(h, 32, ts); str(h, 34, url); } return h.toByteArray();
  }
  static long e7(double deg) { return Math.round(deg * 1e7); } // granularité 100 nd → unités de 1e-7 degré
  static byte[] nodes(long[] ids, double[] lat, double[] lon) {
    long[] la = new long[ids.length], lo = new long[ids.length];
    for (int i = 0; i < ids.length; i++) { la[i] = e7(lat[i]); lo[i] = e7(lon[i]); }
    ByteArrayOutputStream d = new ByteArrayOutputStream(); bytes(d, 1, packed(ids, true, true)); bytes(d, 8, packed(la, true, true)); bytes(d, 9, packed(lo, true, true));
    ByteArrayOutputStream g = new ByteArrayOutputStream(); bytes(g, 2, d.toByteArray());
    ByteArrayOutputStream blk = new ByteArrayOutputStream(); bytes(blk, 1, new byte[] {10, 0}); bytes(blk, 2, g.toByteArray()); return blk.toByteArray();
  }
  /** ways : {id, highway, maxspeed, refs…} ; table de chaînes commune. */
  static byte[] ways(Object[][] ws) {
    List<String> st = new ArrayList<>(Arrays.asList("", "highway", "maxspeed"));
    ByteArrayOutputStream g = new ByteArrayOutputStream();
    for (Object[] w : ws) {
      for (int i = 1; i <= 2; i++) if (!st.contains((String) w[i])) st.add((String) w[i]);
      long[] refs = (long[]) w[3];
      ByteArrayOutputStream wb = new ByteArrayOutputStream(); num(wb, 1, (Long) w[0]);
      bytes(wb, 2, packed(new long[] {1, 2}, false, false)); bytes(wb, 3, packed(new long[] {st.indexOf(w[1]), st.indexOf(w[2])}, false, false));
      bytes(wb, 8, packed(refs, true, true)); bytes(g, 3, wb.toByteArray());
    }
    ByteArrayOutputStream table = new ByteArrayOutputStream(); for (String s : st) str(table, 1, s);
    ByteArrayOutputStream blk = new ByteArrayOutputStream(); bytes(blk, 1, table.toByteArray()); bytes(blk, 2, g.toByteArray()); return blk.toByteArray();
  }
  static PbfLimits.Steps steps(final boolean cancel) { return new PbfLimits.Steps() { public void step(int p, long b) {} public boolean cancelled() { return cancel; } }; }

  public static void main(String[] a) throws Exception {
    File f = File.createTempFile("zgr", ".osm.pbf"); f.deleteOnExit();
    ByteArrayOutputStream file = new ByteArrayOutputStream();
    blob(file, "OSMHeader", header("DenseNodes", "https://download.geofabrik.de/europe/test/region-exemple/updates", 1765400000L), true);
    // route nord-sud à 50 (lon 2.0), route est-ouest à 90 (lat 45.02) ; points 1-3 en zlib, 4-6 sans compression
    blob(file, "OSMData", nodes(new long[] {1, 2, 3}, new double[] {45.000, 45.010, 45.030}, new double[] {2.0, 2.0, 2.0}), true);
    blob(file, "OSMData", nodes(new long[] {4, 5, 6}, new double[] {45.02, 45.02, 44.9}, new double[] {1.98, 2.02, 2.1}), false);
    blob(file, "OSMData", ways(new Object[][] {
        {10L, "primary", "50", new long[] {1, 2, 3}},
        {11L, "secondary", "90", new long[] {4, 99, 5}},        // point 99 absent du fichier : ignoré
        {12L, "footway", "30", new long[] {1, 6}},              // chemin piéton : non retenu
        {13L, "residential", "signals", new long[] {2, 6}},     // pas de limite chiffrée
        {14L, "tertiary", "300", new long[] {2, 6}}}), true);   // valeur hors bornes
    try (FileOutputStream o = new FileOutputStream(f)) { file.writeTo(o); }

    PbfReader.Header h = PbfReader.header(f);
    t("en-tête : région « " + h.region() + " »", h.region().equals("region-exemple"));
    t("en-tête : date des données", h.dataMs() == 1765400000000L);
    LimitZone z = PbfLimits.read(f, "GF-REGION-EXEMPLE", "Région exemple", steps(false));
    t("2 tronçons retenus : " + z.ways(), z.ways() == 2);
    t("sur la route à 50", z.lookup(45.005, 2.0) == 50);
    t("sur la route à 90 (malgré un point absent)", z.lookup(45.02, 2.0) == 90 || z.lookup(45.02, 2.01) == 90);
    t("chemin piéton ignoré", z.lookup(44.95, 2.05) == 0);
    t("date de la zone = date des données", z.at == 1765400000000L);
    t("code et nom", z.code.equals("GF-REGION-EXEMPLE") && z.name.equals("Région exemple"));
    boolean refused = false; try { PbfLimits.read(f, "X", "X", steps(true)); } catch (IOException e) { refused = e.getMessage().contains("annulé"); }
    t("annulation", refused);
    // ---- fichiers refusés ----
    File bad = File.createTempFile("zgr", ".pbf"); bad.deleteOnExit();
    try (FileOutputStream o = new FileOutputStream(bad)) { o.write("pas un fichier OSM, juste du texte".getBytes()); }
    refused = false; try { PbfReader.header(bad); } catch (IOException e) { refused = true; }
    t("fichier texte refusé", refused);
    ByteArrayOutputStream hist = new ByteArrayOutputStream(); blob(hist, "OSMHeader", header("HistoricalInformation", null, 0), false);
    try (FileOutputStream o = new FileOutputStream(bad)) { hist.writeTo(o); }
    refused = false; try { PbfReader.header(bad); } catch (IOException e) { refused = e.getMessage().contains("HistoricalInformation"); }
    t("fichier d'historique refusé", refused);
    ByteArrayOutputStream cut = new ByteArrayOutputStream(); cut.write(file.toByteArray(), 0, file.size() - 20);
    try (FileOutputStream o = new FileOutputStream(bad)) { cut.writeTo(o); }
    refused = false; try { PbfLimits.read(bad, "X", "X", steps(false)); } catch (IOException e) { refused = true; }
    t("fichier coupé refusé", refused);
    // ---- vrai extrait (facultatif) : nombre de tronçons ----
    if (a.length > 1) {
      long t0 = System.currentTimeMillis();
      LimitZone real = PbfLimits.read(new File(a[0]), "GF-X", "X", steps(false));
      t("vrai extrait : " + real.ways() + " tronçons en " + (System.currentTimeMillis() - t0) / 1000.0 + " s (attendu " + a[1] + ")", real.ways() == Integer.parseInt(a[1]));
    }
    System.out.println("PbfTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
