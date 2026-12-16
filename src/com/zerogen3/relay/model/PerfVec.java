package com.zerogen3.relay.model;

/** Calcul vectoriel de la mesure de performance (0.11.0), vecteurs à 3 composantes. */
final class PerfVec {
  private PerfVec() {}

  static double dot(double[] a, double... b) {
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  }

  static double norm(double... v) {
    return Math.sqrt(dot(v, v));
  }

  static void add(double[] into, double... v) {
    for (int j = 0; j < 3; j++) {
      into[j] += v[j];
    }
  }

  /** Vecteur unitaire de même direction ; axe x du téléphone si le vecteur est nul. */
  static double[] unit(double... v) {
    double n = norm(v);
    return n == 0 ? new double[] {1, 0, 0} : new double[] {v[0] / n, v[1] / n, v[2] / n};
  }

  /** Accélération (x, y, z) sans la pesanteur g, ramenée dans le plan horizontal. */
  static double[] horizontal(double[] g, double x, double y, double z) {
    double gn2 = dot(g, g);
    double lx = x - g[0];
    double ly = y - g[1];
    double lz = z - g[2];
    double p = (lx * g[0] + ly * g[1] + lz * g[2]) / gn2;
    return new double[] {lx - p * g[0], ly - p * g[1], lz - p * g[2]};
  }
}
