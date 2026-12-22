import com.zerogen3.relay.model.LimitZone;
import com.zerogen3.relay.model.OsmJson;
import com.zerogen3.relay.model.SpeedLimit;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Zones hors ligne (0.9.33) : lecture Overpass, fichier compact, recherche à 30 m. Argument facultatif : vraie réponse + points. */
public class LimitZoneTest {
  static int ok, ko;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }
  static double north(double m) { return m / 111195.0; }

  public static void main(String[] a) throws Exception {
    // route nord-sud à 50 (lon -0.5), route est-ouest à 90 (lat 45.02), voie sans limite chiffrée, élément sans géométrie
    String js = "{\"version\":0.6,\"generator\":\"t\",\"osm3s\":{\"copyright\":\"ODbL\"},\"elements\":["
        + "{\"type\":\"way\",\"id\":1,\"bounds\":{\"minlat\":45},\"geometry\":[{\"lat\":45.000,\"lon\":-0.5},{\"lat\":45.010,\"lon\":-0.5},{\"lat\":45.030,\"lon\":-0.5}],\"tags\":{\"highway\":\"primary\",\"maxspeed\":\"50\",\"name\":\"Rue \\\"test\\\" \\u00e9\"}},"
        + "{\"type\":\"way\",\"id\":2,\"geometry\":[{\"lat\":45.02,\"lon\":-0.52},{\"lat\":45.02,\"lon\":-0.48}],\"tags\":{\"maxspeed\":\"90\"}},"
        + "{\"type\":\"way\",\"id\":3,\"geometry\":[{\"lat\":44.9,\"lon\":-0.6},{\"lat\":44.91,\"lon\":-0.6}],\"tags\":{\"maxspeed\":\"signals\"}},"
        + "{\"type\":\"way\",\"id\":4,\"tags\":{\"maxspeed\":\"30\"}}"
        + "]}";
    LimitZone z = LimitZone.fromOverpass(new StringReader(js), "FR-33", "Gironde", 1000L);
    LimitZone zp = LimitZone.fromOverpass(new StringReader(com.zerogen3.relay.testutil.JsonPretty.of(js)), "FR-33", "Gironde", 1000L);
    t("réponse indentée (format réel d'Overpass) : " + zp.ways() + " tronçons", zp.ways() == 2 && zp.lookup(45.005, -0.5) == 50);
    t("2 tronçons gardés (limite chiffrée et géométrie) : " + z.ways(), z.ways() == 2);
    t("sur la route à 50", z.lookup(45.005, -0.5) == 50);
    t("à 20 m de la route à 50", z.lookup(45.005, -0.5 + 20 / 78700.0) == 50);
    t("à 45 m : rien (30 m max)", z.lookup(45.005, -0.5 + 45 / 78700.0) == 0);
    t("croisement : la plus proche (90 à 5 m, 50 à 25 m)", z.lookup(45.02 + north(5), -0.5 + 25 / 78700.0) == 90);
    t("case voisine (limite de case à 45.01)", z.lookup(45.0099999, -0.5 + 10 / 78700.0) == 50 && z.lookup(45.0100001, -0.5) == 50);
    t("loin : rien", z.lookup(44.0, 1.0) == 0);
    t("voie « signals » : ignorée", z.lookup(44.905, -0.6) == 0);
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); z.write(bo);
    LimitZone r = LimitZone.read(new ByteArrayInputStream(bo.toByteArray()));
    t("relu : code, nom, date, tronçons", r.code.equals("FR-33") && r.name.equals("Gironde") && r.at == 1000L && r.ways() == 2);
    t("relu : mêmes recherches", r.lookup(45.005, -0.5) == 50 && r.lookup(45.02, -0.49) == 90);
    byte[] bad = bo.toByteArray().clone(); bad[bad.length / 2] ^= 0x55;
    boolean refused = false; try { LimitZone.read(new ByteArrayInputStream(bad)); } catch (IOException e) { refused = true; }
    t("fichier abîmé refusé", refused);
    refused = false; try { LimitZone.read(new ByteArrayInputStream("pas une zone".getBytes())); } catch (IOException e) { refused = true; }
    t("fichier étranger refusé", refused);
    refused = false; try { LimitZone.fromOverpass(new StringReader("{\"elements\":[],\"remark\":\"runtime error: Query timed out\"}"), "X", "X", 0); } catch (IOException e) { refused = e.getMessage().contains("timed out"); }
    t("Overpass « remark » (délai dépassé) : échec", refused);
    refused = false; try { LimitZone.fromOverpass(new StringReader("{\"elements\":[{\"type\":\"way\""), "X", "X", 0); } catch (IOException e) { refused = true; }
    t("réponse coupée : échec", refused);
    refused = false; try { LimitZone.fromOverpass(new StringReader("<?xml?><osm>error</osm>"), "X", "X", 0); } catch (IOException e) { refused = true; }
    t("réponse non JSON : échec", refused);
    if (a.length == 2) real(a[0], a[1]);
    System.out.println("LimitZoneTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }

  /** Vraie réponse : comparaison avec une recherche exhaustive (tous les tronçons). */
  @SuppressWarnings("unchecked")
  static void real(String file, String ptsFile) throws Exception {
    long t0 = System.currentTimeMillis();
    LimitZone z = LimitZone.fromOverpass(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), "MQ", "Martinique", 0);
    long t1 = System.currentTimeMillis();
    final List<double[]> geo = new ArrayList<double[]>(); final List<Integer> lim = new ArrayList<Integer>();
    OsmJson.read(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), e -> {
      Object ms = ((Map<String, Object>) e.get("tags")).get("maxspeed"); int v = SpeedLimit.parse((String) ms);
      if (v <= 0 || v > 255) return;
      List<Object> g = (List<Object>) e.get("geometry"); double[] p = new double[g.size() * 2];
      for (int i = 0; i < g.size(); i++) { Map<String, Object> q = (Map<String, Object>) g.get(i); p[2*i] = (Double) q.get("lat"); p[2*i+1] = (Double) q.get("lon"); }
      geo.add(p); lim.add(v); });
    String txt = new String(java.nio.file.Files.readAllBytes(new File(ptsFile).toPath()));
    List<double[]> pts = new ArrayList<double[]>();
    for (String s : txt.replace("[[", "").replace("]]", "").split("\\],\\s*\\[")) { String[] x = s.split(","); pts.add(new double[] {Double.parseDouble(x[0]), Double.parseDouble(x[1])}); }
    Random rnd = new Random(2);
    for (int i = 0; i < 300; i++) { double[] p = pts.get(i); pts.add(new double[] {p[0] + (rnd.nextDouble() - 0.5) * 0.0008, p[1] + (rnd.nextDouble() - 0.5) * 0.0008}); }
    int same = 0, found = 0; long tl = 0;
    for (double[] p : pts) {
      double best = LimitZone.NEAR_M; int want = 0;
      for (int w = 0; w < geo.size(); w++) { double[] g = geo.get(w);
        for (int k = 0; k + 1 < g.length; k += 2) { int q = k + 3 < g.length ? k + 2 : k;
          double d = com.zerogen3.relay.model.Geo.segDist(p[0], p[1], g[k], g[k+1], g[q], g[q+1]); if (d <= best) { best = d; want = lim.get(w); } } }
      long s0 = System.nanoTime(); int got = z.lookup(p[0], p[1]); tl += System.nanoTime() - s0;
      if (got == want) same++; if (got > 0) found++;
    }
    System.out.println("vraie réponse : " + z.ways() + " tronçons lus en " + (t1 - t0) + " ms ; " + same + "/" + pts.size() + " recherches identiques à l'exhaustive (" + found + " avec limite) ; " + (tl / pts.size() / 1000) + " µs par recherche");
    t("vraie réponse : toutes les recherches identiques", same == pts.size());
    ByteArrayOutputStream bo = new ByteArrayOutputStream(); z.write(bo);
    System.out.println("fichier compact : " + bo.size() / 1024 + " Ko");
  }
}
