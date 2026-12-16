package com.zerogen3.relay.model;

/**
 * Départ d'un essai (0.11.0) : accélération horizontale au-dessus de 1 m/s² pendant 0,1 s. Axe
 * avant = moyenne de l'accélération depuis le déclenchement ; instant du départ = début de la
 * montée (au-dessus de 0,3 m/s²), retrouvé dans les mesures gardées (1,3 s).
 */
final class PerfStart {
  static final double TRIG_ACC = 1.0;
  static final long TRIG_NS = 100000000L;
  static final double START_ACC = 0.3;
  static final int RING = 256;

  private final long[] rt = new long[RING];
  private final double[][] rh = new double[RING][];
  private int count;
  private long trigSince = -1;
  private double[] fwd = {1, 0, 0};
  private int from;

  /** Nouvelle attente du départ. */
  void reset() {
    count = 0;
    trigSince = -1;
  }

  /** Accélération horizontale h à l'instant t ; vrai au moment du départ. */
  boolean offer(long t, double... h) {
    rt[count % RING] = t;
    rh[count % RING] = h;
    count++;
    if (PerfVec.norm(h) < TRIG_ACC) {
      trigSince = -1;
      return false;
    }
    if (trigSince < 0) {
      trigSince = t;
    }
    if (t - trigSince < TRIG_NS) {
      return false;
    }
    locate();
    return true;
  }

  /** Vrai si l'accélération horizontale reste faible (moto à l'arrêt, sans déclenchement). */
  boolean quiet() {
    return trigSince < 0;
  }

  private void locate() {
    int first = Math.max(0, count - RING);
    double[] f = new double[3];
    int start = count - 1;
    for (int i = count - 1; i >= first && rt[i % RING] >= trigSince; i--) {
      PerfVec.add(f, rh[i % RING]);
      start = i;
    }
    while (start - 1 >= first && PerfVec.norm(rh[(start - 1) % RING]) >= START_ACC) {
      start--;
    }
    fwd = PerfVec.unit(f);
    from = start;
  }

  /** Axe avant (unitaire, repère du téléphone). */
  double[] forward() {
    return fwd.clone();
  }

  /** Instant du départ (ns). */
  long t0() {
    return rt[from % RING];
  }

  /** Mesures gardées depuis le départ, projetées sur l'axe avant, ajoutées au segment. */
  void replay(PerfSeg seg) {
    for (int i = from; i < count; i++) {
      seg.add(rt[i % RING], PerfVec.dot(rh[i % RING], fwd));
    }
  }
}
