package com.zerogen3.relay.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Mesure de performance, départ arrêté (0.11.0), sans Android : calibrage (3 s immobile),
 * attente du départ, essai (accéléromètre recalé par le GPS), retour à l'arrêt, fin après N essais
 * ou une durée. Horloge commune aux capteurs et au GPS, en ns (SystemClock.elapsedRealtimeNanos).
 */
public final class PerfRun {
  public static final int OFF = 0;
  public static final int CALIB = 1;
  public static final int READY = 2;
  public static final int RUN = 3;
  public static final int WAIT = 4;
  public static final int END = 5;
  static final int CALIB_BLOCKS = 6;
  static final int REARM_BLOCKS = 2;
  static final long CONFIRM_NS = 3000000000L;
  static final double CONFIRM_SPEED = 2.0;
  static final long RUN_MAX_NS = 30000000000L;
  static final long GPS_LOST_NS = 3000000000L;
  static final double DROP = 10 / 3.6;
  static final long END_SHOW_NS = 30000000000L;
  static final double G = 9.80665;
  static final double SMOOTH = 0.05;

  private final double[] thr;
  private final int runs;
  private final long durNs;
  private final PerfStill still = new PerfStill();
  private final PerfSeg seg = new PerfSeg();
  private final List<double[]> results = new ArrayList<double[]>();
  private final PerfStart starter = new PerfStart();
  private int phase = OFF;
  private long endAt = -1;
  private long endShown = -1;
  private double[] grav;
  private double[] fwd;
  private long t0;
  private long lastGps;
  private double vmax;
  private double maxG;
  private double smoothA;
  private boolean[] done;
  private double[] cur;
  private int counted;
  private long waitAt;
  private int soc = -1;
  private int runSoc = -1;

  /**
   * Seuils en m/s, croissants ; runs = nombre d'essais (0 : durée) ; durNs = durée de la mesure en
   * ns (0 : nombre d'essais).
   */
  public PerfRun(double[] thresholds, int runs, long durNs) {
    this.thr = thresholds.clone();
    this.runs = runs;
    this.durNs = durNs;
  }

  /** Début de la mesure : calibrage. */
  public void start(long now) {
    phase = CALIB;
    endAt = durNs > 0 ? now + durNs : -1;
  }

  /** Étape en cours (OFF, CALIB, READY, RUN, WAIT, END). */
  public int phase() {
    return phase;
  }

  /** Essai en cours ou suivant (1, 2…). */
  public int run() {
    return counted + 1;
  }

  /** Nombre d'essais prévu (0 : durée). */
  public int runs() {
    return runs;
  }

  /** Temps de l'essai en cours en s (NaN : seuil non atteint), null hors essai. */
  public double[] current() {
    return cur == null ? null : cur.clone();
  }

  /** Essais terminés : temps par seuil (s, NaN si non atteint), vitesse max (m/s), G max, %. */
  public List<double[]> results() {
    return new ArrayList<double[]>(results);
  }

  /** Dernier % de batterie lu (-1 si inconnu) : retenu au départ de chaque essai (0.11.1). */
  public void soc(int value) {
    soc = value;
  }

  /** Fin du dernier essai (ns), pour afficher ses résultats quelques secondes. */
  public long waitAt() {
    return waitAt;
  }

  /** Arrêt demandé : plus rien n'est mesuré. */
  public void stop() {
    phase = OFF;
  }

  /** Position GPS : vitesse en m/s à l'instant t (ns). */
  public void gps(long t, double speed) {
    still.gps(t, speed);
    lastGps = t;
    if (phase == RUN) {
      runGps(t, speed);
    }
  }

  /** Mesure de l'accéléromètre (m/s², repère du téléphone) à l'instant t (ns). */
  public void accel(long t, double x, double y, double z) {
    still.add(t, x, y, z);
    if (phase == CALIB) {
      afterStill(t, CALIB_BLOCKS);
    } else if (phase == WAIT) {
      afterStill(t, REARM_BLOCKS);
    } else if (phase == READY) {
      ready(t, horizontal(x, y, z));
    } else if (phase == RUN) {
      runAccel(t, horizontal(x, y, z));
    }
  }

  /** Contrôles réguliers (1 s) : GPS perdu, durée écoulée, fin de l'affichage final. */
  public void tick(long now) {
    if (phase == RUN && now - lastGps > GPS_LOST_NS) {
      finish();
    }
    if ((phase == READY || phase == WAIT || phase == CALIB) && endAt >= 0 && now >= endAt) {
      end(now);
    }
    if (phase == END && now - endShown >= END_SHOW_NS) {
      phase = OFF;
    }
  }

  private void afterStill(long t, int blocks) {
    if (still.stillBlocks() >= blocks && still.gravity().length > 0) {
      grav = still.gravity();
      phase = READY;
      starter.reset();
    }
    if (endAt >= 0 && t >= endAt) {
      end(t);
    }
  }

  private double[] horizontal(double x, double y, double z) {
    return PerfVec.horizontal(grav, x, y, z);
  }

  private void ready(long t, double... h) {
    if (!starter.offer(t, h)) {
      if (starter.quiet() && still.stillBlocks() > 0 && still.gravity().length > 0) {
        grav = still.gravity();
      }
      return;
    }
    fwd = starter.forward();
    t0 = starter.t0();
    begin();
    starter.replay(seg);
  }

  private void begin() {
    seg.begin(t0, 0);
    done = new boolean[thr.length];
    cur = new double[thr.length];
    java.util.Arrays.fill(cur, Double.NaN);
    vmax = 0;
    maxG = 0;
    smoothA = 0;
    runSoc = soc;
    phase = RUN;
  }

  private void runAccel(long t, double... h) {
    double a = PerfVec.dot(h, fwd);
    smoothA += SMOOTH * (a - smoothA); // environ 0,1 s : le bruit de la route ne compte pas
    maxG = Math.max(maxG, smoothA / G);
    seg.add(t, a);
    if (seg.full()) {
      finish();
    }
  }

  private void runGps(long t, double v) {
    double[] at = seg.close(t, v, thr, done);
    for (int i = 0; i < thr.length; i++) {
      if (!Double.isNaN(at[i])) {
        done[i] = true;
        cur[i] = (at[i] - t0) / 1e9;
      }
    }
    vmax = Math.max(vmax, v);
    boolean noStart = t - t0 > CONFIRM_NS && vmax < CONFIRM_SPEED;
    if (noStart) {
      phase = WAIT; // faux départ (moto poussée, choc) : pas compté
      waitAt = t;
      cur = null;
      still.restart();
      return;
    }
    if (done[thr.length - 1] || v < vmax - DROP || t - t0 > RUN_MAX_NS) {
      finish();
    }
  }

  /** Fin d'un essai : compté si le premier seuil est atteint. */
  private void finish() {
    if (done[0]) {
      double[] r = new double[thr.length + 3];
      System.arraycopy(cur, 0, r, 0, thr.length);
      r[thr.length] = vmax;
      r[thr.length + 1] = maxG;
      r[thr.length + 2] = runSoc;
      results.add(r);
      counted++;
    }
    phase = runs > 0 && counted >= runs ? END : WAIT;
    waitAt = lastGps;
    endShown = lastGps;
    still.restart();
  }

  private void end(long now) {
    phase = END;
    endShown = now;
  }

  /** Essai tout juste terminé (dernier résultat), null s'il n'y en a pas. */
  public double[] lastResult() {
    return results.isEmpty() ? null : results.get(results.size() - 1).clone();
  }

  /** Meilleur temps du seuil i (s), NaN si jamais atteint. */
  public double best(int i) {
    double b = Double.NaN;
    for (double[] r : results) {
      if (!Double.isNaN(r[i]) && (Double.isNaN(b) || r[i] < b)) {
        b = r[i];
      }
    }
    return b;
  }

  /** Moyenne des temps du seuil i (s), NaN si jamais atteint. */
  public double mean(int i) {
    double s = 0;
    int k = 0;
    for (double[] r : results) {
      if (!Double.isNaN(r[i])) {
        s += r[i];
        k++;
      }
    }
    return k == 0 ? Double.NaN : s / k;
  }

}
