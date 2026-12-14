package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Fréquence d'un capteur (0.10.3) : horodatages successifs (ns) → nombre de mesures, intervalles
 * (plus court, moyen, plus long) et fréquence en Hz. Sert à l'étape « Capteurs » de l'installation.
 */
public final class RateStats {
  private long first = -1;
  private long last = -1;
  private long minGap = Long.MAX_VALUE;
  private long maxGap;
  private int count;

  /** Ajoute une mesure (horodatage en nanosecondes, croissant). */
  public void add(long ns) {
    if (last >= 0) {
      long gap = ns - last;
      if (gap <= 0) {
        return; // même horodatage ou retour en arrière : ignoré
      }
      minGap = Math.min(minGap, gap);
      maxGap = Math.max(maxGap, gap);
    } else {
      first = ns;
    }
    last = ns;
    count++;
  }

  /** Nombre de mesures retenues. */
  public int count() {
    return count;
  }

  /** Fréquence moyenne en Hz (0 avec moins de 2 mesures). */
  public double hz() {
    return count < 2 ? 0 : (count - 1) * 1e9 / (last - first);
  }

  /** Intervalle le plus court, en secondes. */
  public double minS() {
    return count < 2 ? 0 : minGap / 1e9;
  }

  /** Intervalle le plus long, en secondes. */
  public double maxS() {
    return count < 2 ? 0 : maxGap / 1e9;
  }

  /** Fréquence lisible : 1,0 Hz ou 200 Hz (virgule en français). */
  public static String hzText(double hz, boolean en) {
    Locale l = en ? Locale.UK : Locale.FRANCE;
    return (hz < 20 ? String.format(l, "%.1f", hz) : String.format(l, "%.0f", hz)) + " Hz";
  }

  /** Durée lisible en secondes, deux décimales : 0,99 s. */
  public static String secText(double s, boolean en) {
    return String.format(en ? Locale.UK : Locale.FRANCE, "%.2f", s);
  }
}
