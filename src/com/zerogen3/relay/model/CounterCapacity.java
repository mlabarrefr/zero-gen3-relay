package com.zerogen3.relay.model;

import java.util.List;

/**
 * Capacité de la batterie d'après le compteur d'énergie de la moto (0.10.4) : somme des kWh
 * consommés ÷ somme des % consommés × 100, sur les trajets qui ont le compteur au départ et à
 * l'arrivée. Marge : ±1 kWh sur le total (pas du compteur ; ±1 de plus à chaque trajet qui ne suit
 * pas le précédent sans écart de compteur) et ±0,82 × √n % sur les % (pas de 1 % à chaque bout de
 * trajet).
 */
public final class CounterCapacity {
  /** Marge au-delà de laquelle la capacité reste « en cours d'estimation » (%). */
  public static final double MAX_MARGIN_PCT = 5;

  private int kwh;
  private int pct;
  private int trips;
  private double capKwh;
  private double marginPct;

  private CounterCapacity() {}

  /** Calcul sur les trajets du journal (les plus anciens d'abord). */
  public static CounterCapacity of(List<Journal.Trip> all) {
    CounterCapacity c = new CounterCapacity();
    int breaks = 0;
    int prevEnd = -1;
    for (Journal.Trip t : all) {
      if (t.kwh0 < 0 || t.kwh1 < t.kwh0 || t.pct() <= 0) {
        continue;
      }
      if (prevEnd < 0 || t.kwh0 != prevEnd) {
        breaks++;
      }
      prevEnd = t.kwh1;
      c.kwh += t.kwh1 - t.kwh0;
      c.pct += t.pct();
      c.trips++;
    }
    if (c.kwh > 0 && c.pct > 0) {
      c.capKwh = c.kwh * 100.0 / c.pct;
      double errKwh = Math.max(1, breaks);
      double errPct = 0.82 * Math.sqrt(c.trips);
      c.marginPct = (errKwh / c.kwh + errPct / c.pct) * 100;
    }
    return c;
  }

  /** kWh consommés (compteur de la moto), sur les trajets retenus. */
  public int kwh() {
    return kwh;
  }

  /** % de batterie consommés, sur les trajets retenus. */
  public int pct() {
    return pct;
  }

  /** Trajets retenus. */
  public int trips() {
    return trips;
  }

  /** Capacité (kWh pour 100 %), 0 si inconnue. */
  public double capKwh() {
    return capKwh;
  }

  /** Marge (± %). */
  public double marginPct() {
    return marginPct;
  }

  /** Assez précise pour être affichée comme mesurée. */
  public boolean settled() {
    return capKwh > 0 && marginPct <= MAX_MARGIN_PCT;
  }
}
