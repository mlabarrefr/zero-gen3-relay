package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Durée d'un trajet guidé (0.11.7) : durée prévue par Google Maps à la première notification,
 * distance à parcourir, puis durée réelle jusqu'à l'arrivée détectée (ou jusqu'à la fin du
 * guidage, marquée « non arrivé »). Sert plus tard à corriger l'heure d'arrivée pour la moto.
 */
public final class GuideRun {
  private boolean on;
  private long start;
  private int etaMin;
  private int destM;

  /** Première notification d'un guidage : rien si un guidage est déjà suivi. */
  public void begin(long now, int etaMin, int destM) {
    if (!on) {
      on = true;
      start = now;
      this.etaMin = etaMin;
      this.destM = destM;
    }
  }

  /** Fin : ligne « début|min prévues|km|min réelles|arrivé (1/0) », ou null si aucun guidage. */
  public String end(long now, boolean arrived) {
    if (!on) {
      return null;
    }
    String l =
        String.format(
            Locale.ROOT,
            "%d|%d|%.1f|%d|%d",
            start,
            etaMin,
            destM / 1000.0,
            Math.round((now - start) / 60000.0),
            arrived ? 1 : 0);
    on = false;
    return l;
  }
}
