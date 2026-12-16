import com.zerogen3.relay.model.PerfRun;
import com.zerogen3.relay.model.PerfText;
import java.util.List;
import java.util.Random;

/** Mesure de performance (0.11.0) : départs arrêtés simulés, téléphone incliné, GPS irrégulier. */
public class PerfTest {
  static int ok, ko;
  static final double G = 9.80665;

  static void check(String name, boolean c, String info) {
    if (c) { ok++; } else { ko++; }
    System.out.println((c ? "OK   " : "ÉCHEC ") + name + " " + info);
  }

  // repère du téléphone : rotation (lacet 30°, tangage 20°, roulis 10°) du repère moto
  static double[][] rot() {
    double y = Math.toRadians(30), p = Math.toRadians(20), r = Math.toRadians(10);
    double[][] rz = {{Math.cos(y), -Math.sin(y), 0}, {Math.sin(y), Math.cos(y), 0}, {0, 0, 1}};
    double[][] ry = {{Math.cos(p), 0, Math.sin(p)}, {0, 1, 0}, {-Math.sin(p), 0, Math.cos(p)}};
    double[][] rx = {{1, 0, 0}, {0, Math.cos(r), -Math.sin(r)}, {0, Math.sin(r), Math.cos(r)}};
    return mul(mul(rz, ry), rx);
  }
  static double[][] mul(double[][] a, double[][] b) {
    double[][] c = new double[3][3];
    for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) c[i][j] += a[i][k] * b[k][j];
    return c;
  }

  /** Simule : arrêt 4 s, accélération 5 m/s² jusqu'à 32 m/s, freinage 6 m/s², arrêt 4 s ; n fois. */
  static PerfRun sim(int n, int runs, long seed, double bias, boolean bump) { return sim(n, runs, seed, bias, bump, false); }
  static PerfRun sim(int n, int runs, long seed, double bias, boolean bump, boolean stopAtEnd) {
    Random rnd = new Random(seed);
    double[][] R = rot();
    PerfRun pr = new PerfRun(PerfText.thresholds(false), runs, 0);
    long ns = 1000000000L;
    pr.start(0);
    double v = 0; int cycle = 0; double tc = 0; int stage = 0;
    long nextGps = (long) (0.5 * ns);
    for (long t = 0; t < 200L * ns; t += 5000000L) {
      double a = 0;
      if (stage == 0 && tc >= 4) { stage = 1; tc = 0; }
      if (stage == 1) { a = 5; if (v >= 32) { stage = 2; } }
      if (stage == 2) { a = -6; if (v <= 0) { v = 0; a = 0; stage = 3; tc = 0; } }
      if (stage == 3 && tc >= 4) { cycle++; stage = cycle >= n ? 9 : 1; tc = 0; }
      double push = bump && t > 2 * ns && t < 2.15 * ns ? 1.5 : 0;   // choc à l'arrêt : 0,15 s
      v = Math.max(0, v + a * 0.005);
      tc += 0.005;
      double[] f = {a + push + rnd.nextGaussian() * 0.2, rnd.nextGaussian() * 0.2, G + rnd.nextGaussian() * 0.2};
      double[] ph = new double[3];
      for (int i = 0; i < 3; i++) { for (int k = 0; k < 3; k++) { ph[i] += R[k][i] * f[k]; } ph[i] += bias; }
      pr.accel(t, ph[0], ph[1], ph[2]);
      if (t >= nextGps) {
        pr.gps(t, Math.max(0, v + rnd.nextGaussian() * 0.1));
        nextGps = t + (long) ((0.99 + rnd.nextDouble() * 0.7) * ns);
      }
      if (t % ns == 0) { pr.tick(t); }
      if (stopAtEnd && pr.phase() == PerfRun.END) { break; }
    }
    return pr;
  }

  public static void main(String[] args) {
    PerfRun pr = sim(3, 3, 1, 0.05, false);
    List<double[]> res = pr.results();
    check("3 essais comptés", res.size() == 3, String.valueOf(res.size()));
    for (int i = 0; i < res.size(); i++) {
      double[] r = res.get(i);
      check("essai " + (i + 1) + " 0-50 ≈ 2,78 s (±0,10)", Math.abs(r[0] - 2.778) <= 0.10, String.format("%.3f", r[0]));
      check("essai " + (i + 1) + " 0-100 ≈ 5,56 s (±0,10)", Math.abs(r[1] - 5.556) <= 0.10, String.format("%.3f", r[1]));
      check("essai " + (i + 1) + " G max ≈ 0,51", Math.abs(r[3] - 5 / G) < 0.15, String.format("%.2f", r[3]));
    }
    check("fin après 3 essais (affichage final ou arrêt)", pr.phase() == PerfRun.END || pr.phase() == PerfRun.OFF, String.valueOf(pr.phase()));
    String end = PerfText.text(sim(3, 3, 1, 0.05, false, true), false, false, 0);
    check("texte de fin", end.startsWith("Meilleur 0-100\n") && end.contains(" · moy. "), end.replace('\n', '|'));
    PerfRun b = sim(1, 1, 2, 0, true);
    check("choc à l'arrêt : pas d'essai en trop", b.results().size() == 1, String.valueOf(b.results().size()));
    PerfRun c = new PerfRun(PerfText.thresholds(false), 3, 0);
    c.start(0);
    check("calibrage", PerfText.text(c, false, false, 0).equals("Restez arrêté 3 s\nCalibrage en cours"), "");
    check("calibrage (anglais)", PerfText.text(c, true, true, 0).equals("Stay still 3 s\nCalibrating"), "");
    for (String t : new String[] {"Restez arrêté 3 s", "Calibrage en cours", "Départ arrêté", "Prêt · essai 1/3", "Mesure en cours", "Arrêtez-vous", "pour l'essai 2/3", "Meilleur 0-100", "6,1 s · moy. 6,3 s", "Mesure terminée", "aucun essai valide", "Measurement over", "Standing start", "Ready · run 1/3"}) {
      if (t.length() > 19) { check("19 caractères au plus : " + t, false, String.valueOf(t.length())); }
    }
    System.out.println("PerfTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) { System.exit(1); }
  }
}
