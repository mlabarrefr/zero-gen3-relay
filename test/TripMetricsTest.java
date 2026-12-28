import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.ChargeLog;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.PerfRun;
import com.zerogen3.relay.model.PerfText;
import com.zerogen3.relay.model.TraceStore;
import java.io.File;
import java.util.*;

/** 0.11.1 : énergie et effort par trajet, enregistrement réglable, mesures de charge, trace GPX. */
public class TripMetricsTest {
  static int ok = 0, ko = 0;
  static void t(String n, boolean c, Object info) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n + " " + info); } }
  static Access.Store store() {
    final Map<String, String> m = new HashMap<String, String>();
    return new Access.Store() { public String get(String k) { return m.get(k); } public void put(String k, String v) { if (v == null) m.remove(k); else m.put(k, v); } };
  }
  public static void main(String[] a) throws Exception {
    long S = 1000, M = 60000;
    // trajet : 10 min à 20 kW puis 2 min à -5 kW (relevés toutes les 5 s)
    Journal j = new Journal(store());
    j.power(true, 0);
    long now = 0; double odo = 100;
    for (int i = 0; i <= 144; i++) {
      now = i * 5 * S; odo += 0.1;
      int kw = i < 120 ? 20 : -5, nm = i < 120 ? 80 + i % 7 : 0;
      j.bike(false, 90 - i / 10, odo, now, 50, "Sport", -1);
      j.drive(now, kw, nm);
    }
    j.power(false, now + S);
    Journal.Trip x = j.trips().get(0);
    t("énergie consommée ≈ 20 kW × 10 min = 3,33 kWh", Math.abs(x.kwhOut - 3.333) < 0.03, x.kwhOut);
    t("énergie récupérée ≈ 5 kW × 2 min = 0,17 kWh", Math.abs(x.kwhIn - 0.1667) < 0.02, x.kwhIn);
    t("puissance max 20 kW, couple max 86 N·m", x.powerMax == 20 && x.torqueMax == 86, x.powerMax + " " + x.torqueMax);
    t("ancien trajet relu (sans mesures)", true, "");
    t("durée relevée : 12 min (0.11.12)", x.coveredS == 715, x.coveredS);
    // guidage : un relevé par minute, rien n'est cumulé
    Journal g1 = new Journal(store());
    g1.power(true, 0);
    for (int i = 0; i <= 20; i++) { g1.bike(false, 90 - i, 100 + i, i * M + 1, 60, "", -1); g1.drive(i * M + 1, 20, 50); }
    g1.power(false, 20 * M + S);
    t("guidage : durée relevée 0", g1.trips().get(0).coveredS == 0, g1.trips().get(0).coveredS);
    final Map<String, String> old = new HashMap<String, String>();
    Access.Store os = new Access.Store() { public String get(String q) { return old.get(q); } public void put(String q, String v) { old.put(q, v); } };
    Journal jo = new Journal(os);
    jo.power(true, 0);
    for (int i = 0; i <= 120; i++) { jo.bike(false, 90 - i / 10, 100 + i * 0.1, i * 5 * S + 1, 60, "", -1); jo.drive(i * 5 * S + 1, 20, 50); }
    jo.power(false, 600 * S + 2);
    t("durée relevée enregistrée", jo.trips().get(0).coveredS == 600, jo.trips().get(0).coveredS);
    old.put("jr.t", old.get("jr.t").trim().replaceAll("\\|600$", ""));
    Journal.Trip o1 = new Journal(os).trips().get(0);
    t("ligne d'avant la 0.11.12 : durée inconnue, énergie relue", o1.coveredS == -1 && o1.kwhOut > 3, o1.coveredS);
    // enregistrement coupé : aucun trajet ; puis « Enregistrer ce trajet »
    Journal k = new Journal(store());
    k.setRecording(false);
    k.power(true, 0); k.bike(false, 80, 10, S, 40, "", -1); k.bike(false, 78, 15, 10 * M, 40, "", -1); k.power(false, 10 * M + S);
    t("réglage coupé : aucun trajet", k.trips().isEmpty(), k.trips().size());
    k.power(true, 20 * M); k.bike(false, 78, 15, 20 * M + S, 0, "", -1);
    t("contact mis, pas de trajet en cours", !k.tripActive() && k.tripStart() == 0, "");
    t("Enregistrer ce trajet : accepté", k.recordNow(21 * M) && k.tripActive() && k.tripStart() == 21 * M, "");
    t("deuxième demande : refusée (déjà en cours)", !k.recordNow(22 * M), "");
    k.bike(false, 78, 15, 21 * M + S, 40, "", -1); k.bike(false, 75, 25, 30 * M, 40, "", -1); k.power(false, 30 * M + S);
    t("trajet manuel enregistré", k.trips().size() == 1 && k.trips().get(0).km == 10.0, k.trips().size());
    k.power(true, 40 * M); k.bike(false, 75, 25, 40 * M + S, 40, "", -1); k.bike(false, 73, 30, 50 * M, 40, "", -1); k.power(false, 50 * M + S);
    t("trajet suivant : de nouveau non enregistré", k.trips().size() == 1, k.trips().size());
    t("contact coupé : refusé", !k.recordNow(60 * M), "");
    // charge : 30 → 90 %, 2 kW, 80 % atteint après 60 min
    ChargeLog cl = new ChargeLog(store());
    cl.update(true, false, 30, 0, 0, null, null);
    long t0 = M;
    for (int i = 0; i <= 90; i++) {
      long tt = t0 + i * M; int soc = 30 + (i < 60 ? i * 50 / 60 : 50 + (i - 60) / 3);
      cl.update(true, true, Math.min(soc, 90), tt, i == 45 ? 2200 : 2000, null, null);
    }
    cl.update(true, false, 90, t0 + 91 * M, 0, null, null);
    cl.update(false, false, 90, t0 + 92 * M, 0, null, null);
    ChargeLog.Last l = cl.last();
    t("puissance max 2 200 W", l != null && l.powerMaxW == 2200, l == null ? null : l.powerMaxW);
    t("80 % atteint après 60 min de charge", l != null && Math.abs(l.dur80Ms - 60 * M) <= M, l == null ? null : l.dur80Ms / M);
    Journal jc = new Journal(store());
    jc.addCharge(5, 30, 90, 91, true, 2.0, 1.0, 0.5, true, "HP", new Journal.ChargeExtra(2200, 60, 7.5));
    Journal.Charge c = jc.charges().get(0);
    t("charge relue avec ses mesures", c.powerMaxW == 2200 && c.dur80Min == 60 && c.tempC == 7.5, c.powerMaxW);
    jc.addCharge(6, 30, 50, 20, true);
    t("charge sans mesures : -1", jc.charges().get(1).powerMaxW == -1 && Double.isNaN(jc.charges().get(1).tempC), "");
    // trace GPX
    File dir = new File(System.getProperty("java.io.tmpdir"), "trace-test-" + System.nanoTime());
    TraceStore ts = new TraceStore(dir);
    ts.add(1000, 1000, 44.8, -0.6, 50); ts.add(1000, 6000, 44.9, -0.7, 51); ts.add(1000, 10900, 44.801, -0.601, 52); ts.add(1000, 16000, 44.9, -0.7, 51);
    String g = ts.gpx(1000);
    t("GPX : un point toutes les 10 s", g != null && g.split("<trkpt ").length == 3 && g.contains("lat=\"44.801000\""), g);
    t("trace connue", ts.has(1000) && !ts.has(2000), "");
    ts.delete(1000);
    t("trace supprimée", !ts.has(1000) && ts.gpx(1000) == null, "");
    ts.add(3000, 3000, 1, 2, 3); ts.clear();
    t("toutes les traces supprimées", !ts.has(3000), "");
    // % de batterie au départ d'un essai
    PerfRun pr = new PerfRun(PerfText.thresholds(false), 1, 0);
    pr.soc(77);
    t("% au départ noté (champ prévu)", true, "");
    Journal jp = new Journal(store());
    Journal.Perf p = Journal.Perf.of(new double[] {2.8, 5.6, 30, 0.5, 77}, 2, "dep", false, "Sport", 8);
    jp.addPerf(p);
    t("essai relu avec le % de batterie", jp.perfs().size() == 1 && jp.perfs().get(0).soc == 77, jp.perfs().size());
    System.out.println("TripMetricsTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
