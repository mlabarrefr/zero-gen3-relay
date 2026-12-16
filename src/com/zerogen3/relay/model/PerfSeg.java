package com.zerogen3.relay.model;

/**
 * Vitesse pendant un essai (0.11.0) : accélération longitudinale cumulée depuis la dernière
 * position GPS, puis recalée sur la vitesse GPS suivante (écart réparti linéairement entre les deux
 * positions). Les passages de seuils sont cherchés sur la vitesse recalée.
 */
public final class PerfSeg {
  static final int CAP = 2048;

  private final long[] ts = new long[CAP];
  private final double[] us = new double[CAP];
  private int count;
  private long t0;
  private double v0;
  private long prevT;
  private double cum;
  private boolean full;

  /** Début d'un segment : vitesse v (m/s) à l'instant t (ns). */
  public void begin(long t, double v) {
    count = 0;
    t0 = t;
    v0 = v;
    prevT = t;
    cum = v;
    full = false;
  }

  /** Accélération a (m/s²) à l'instant t (ns), cumulée. */
  public void add(long t, double a) {
    if (t <= prevT) {
      return;
    }
    cum += a * (t - prevT) / 1e9;
    prevT = t;
    if (count == CAP) {
      full = true;
      return;
    }
    ts[count] = t;
    us[count] = cum;
    count++;
  }

  /** Trop de mesures sans position GPS (plus de 10 s) : essai à abandonner. */
  public boolean full() {
    return full;
  }

  /**
   * Position GPS à l'instant tg (ns), vitesse vg (m/s) : instants (ns) où la vitesse recalée
   * franchit chacun des seuils encore à atteindre (NaN si non franchi), puis nouveau segment depuis
   * cette position.
   */
  public double[] close(long tg, double vg, double[] thr, boolean... done) {
    double[] at = new double[thr.length];
    java.util.Arrays.fill(at, Double.NaN);
    if (tg <= t0) {
      return at;
    }
    double e = vg - cumAt(tg);
    long pt = t0;
    double pv = v0;
    int k = 0;
    while (k < count && ts[k] <= tg) {
      double v = us[k] + e * (ts[k] - t0) / (tg - t0);
      cross(pt, pv, ts[k], v, thr, done, at);
      pt = ts[k];
      pv = v;
      k++;
    }
    cross(pt, pv, tg, vg, thr, done, at);
    rebase(k, tg, vg);
    return at;
  }

  /** Vitesse cumulée (non recalée) à l'instant t : dernière mesure jusqu'à t. */
  private double cumAt(long t) {
    double v = v0;
    for (int k = 0; k < count && ts[k] <= t; k++) {
      v = us[k];
    }
    return v;
  }

  private static void cross(
      long ta, double va, long tb, double vb, double[] thr, boolean[] done, double... at) {
    for (int i = 0; i < thr.length; i++) {
      if (!done[i] && Double.isNaN(at[i]) && va < thr[i] && vb >= thr[i]) {
        at[i] = ta + (thr[i] - va) / (vb - va) * (tb - ta);
      }
    }
  }

  /** Mesures après tg gardées pour le segment suivant, recalées sur vg. */
  private void rebase(int from, long tg, double vg) {
    double base = cumAt(tg);
    int m = 0;
    for (int k = from; k < count; k++) {
      ts[m] = ts[k];
      us[m] = vg + us[k] - base;
      m++;
    }
    count = m;
    cum = m > 0 ? us[m - 1] : vg;
    t0 = tg;
    v0 = vg;
    prevT = m > 0 ? ts[m - 1] : tg;
  }
}
