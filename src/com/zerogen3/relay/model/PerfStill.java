package com.zerogen3.relay.model;

/**
 * Moto immobile (0.11.0) : mesures de l'accéléromètre regroupées par blocs de 0,5 s ; un bloc est
 * « immobile » si la norme varie peu et si le GPS donne moins de 1 m/s depuis moins de 3 s. Donne
 * aussi la pesanteur (moyenne des derniers blocs immobiles) dans le repère du téléphone.
 */
public final class PerfStill {
  static final long BLOCK_NS = 500000000L;
  static final double MAX_STD = 0.25;
  static final double MAX_SPEED = 1.0;
  static final long GPS_FRESH_NS = 3000000000L;
  static final int KEEP = 6;

  private long blockStart = -1;
  private int count;
  private double sx;
  private double sy;
  private double sz;
  private double sm;
  private double sm2;
  private int stillBlocks;
  private final double[][] last = new double[KEEP][];
  private int lastN;
  private double gpsSpeed = Double.NaN;
  private long gpsAt = -1;

  /** Vitesse GPS reçue (m/s) à l'instant t (ns). */
  public void gps(long t, double speed) {
    gpsSpeed = speed;
    gpsAt = t;
  }

  /** Une mesure de l'accéléromètre (m/s²) à l'instant t (ns). */
  public void add(long t, double x, double y, double z) {
    if (blockStart < 0) {
      blockStart = t;
    }
    if (t - blockStart >= BLOCK_NS) {
      close(t);
      blockStart = t;
    }
    count++;
    sx += x;
    sy += y;
    sz += z;
    double m = Math.sqrt(x * x + y * y + z * z);
    sm += m;
    sm2 += m * m;
  }

  private void close(long t) {
    boolean still = count > 1 && std() <= MAX_STD && gpsStill(t);
    if (still) {
      stillBlocks++;
      last[lastN % KEEP] = new double[] {sx / count, sy / count, sz / count};
      lastN++;
    } else {
      stillBlocks = 0;
    }
    count = 0;
    sx = 0;
    sy = 0;
    sz = 0;
    sm = 0;
    sm2 = 0;
  }

  private double std() {
    double mean = sm / count;
    return Math.sqrt(Math.max(0, sm2 / count - mean * mean));
  }

  private boolean gpsStill(long t) {
    return gpsAt >= 0 && t - gpsAt <= GPS_FRESH_NS && gpsSpeed < MAX_SPEED;
  }

  /** Nombre de blocs immobiles consécutifs (2 par seconde). */
  public int stillBlocks() {
    return stillBlocks;
  }

  /** Remet le décompte des blocs immobiles à zéro (nouvelle attente). */
  public void restart() {
    stillBlocks = 0;
  }

  /** Pesanteur moyenne (m/s², repère du téléphone), tableau vide sans bloc immobile. */
  public double[] gravity() {
    int k = Math.min(lastN, KEEP);
    if (k == 0) {
      return new double[0];
    }
    double[] g = new double[3];
    for (int i = 0; i < k; i++) {
      for (int j = 0; j < 3; j++) {
        g[j] += last[i][j] / k;
      }
    }
    return g;
  }
}
