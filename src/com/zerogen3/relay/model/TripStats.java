package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Valeurs ajoutées à chaque trajet (0.10.4), toutes lues sur la moto pendant le trajet : vitesse
 * maximale, temps en mouvement et à l'arrêt, mode au départ et changements, température au départ
 * et à l'arrivée, compteur d'énergie de la moto (kWh) et kilométrage au départ et à l'arrivée.
 */
public final class TripStats {
  /** Vitesse à partir de laquelle la moto roule (km/h). */
  static final double MOVING_KMH = 3;

  /** Écart au-delà duquel deux relevés ne comptent pas dans les temps (trames manquées). */
  static final long MAX_GAP_MS = 60000;

  double vmax;
  long movingMs;
  long stopMs;
  String mode = "";
  int modeChanges;
  double temp0 = Double.NaN;
  double temp1 = Double.NaN;
  int kwh0 = -1;
  int kwh1 = -1;
  double odo0 = -1;
  double odo1 = -1;
  private long lastAt;
  private double lastKmh;
  private String lastMode = "";

  void reset() {
    vmax = 0;
    movingMs = 0;
    stopMs = 0;
    mode = "";
    modeChanges = 0;
    temp0 = Double.NaN;
    temp1 = Double.NaN;
    kwh0 = -1;
    kwh1 = -1;
    odo0 = -1;
    odo1 = -1;
    lastAt = 0;
    lastKmh = 0;
    lastMode = "";
  }

  /**
   * Relevé de la moto : vitesse (km/h), mode actif ("" si inconnu), compteur d'énergie (kWh, -1 si
   * inconnu), kilométrage (-1 si inconnu).
   */
  void sample(long now, double kmh, String m, int kwh, double odo) {
    times(now, kmh);
    mode(m);
    if (odo >= 0) {
      odo0 = odo0 < 0 ? odo : odo0;
      odo1 = odo;
    }
    if (kwh >= 0) {
      kwh0 = kwh0 < 0 ? kwh : kwh0;
      kwh1 = kwh;
    }
  }

  /** Temps en mouvement ou à l'arrêt depuis le relevé précédent, vitesse maximale. */
  private void times(long now, double kmh) {
    if (lastAt > 0 && now > lastAt && now - lastAt <= MAX_GAP_MS) {
      if (lastKmh >= MOVING_KMH) {
        movingMs += now - lastAt;
      } else {
        stopMs += now - lastAt;
      }
    }
    lastAt = now;
    lastKmh = kmh;
    vmax = Math.max(vmax, kmh);
  }

  /** Mode au départ et nombre de changements. */
  private void mode(String m) {
    if (m == null || m.length() == 0) {
      return;
    }
    if (mode.length() == 0) {
      mode = m;
    } else if (!m.equals(lastMode)) {
      modeChanges++;
    }
    lastMode = m;
  }

  void temp(double c) {
    if (Double.isNaN(temp0)) {
      temp0 = c;
    }
    temp1 = c;
  }

  /** Champs ajoutés à la ligne du trajet (après le Wh/km), séparés par « | ». */
  String line() {
    return "|"
        + Math.round(vmax)
        + "|"
        + movingMs / 1000
        + "|"
        + stopMs / 1000
        + "|"
        + mode.replace("|", " ").replace("\n", " ")
        + "|"
        + modeChanges
        + "|"
        + num(temp0)
        + "|"
        + num(temp1)
        + "|"
        + kwh0
        + "|"
        + kwh1
        + "|"
        + String.format(Locale.ROOT, "%.1f|%.1f", odo0, odo1);
  }

  private static String num(double v) {
    return Double.isNaN(v) ? "" : String.format(Locale.ROOT, "%.1f", v);
  }

  /** Lit les champs ajoutés (trajets enregistrés à partir de la 0.10.4) ; sinon rien. */
  static void read(Journal.Trip t, String[] p, int at) {
    if (p.length < at + 11) {
      return;
    }
    t.vmax = Integer.parseInt(p[at]);
    t.movingS = Integer.parseInt(p[at + 1]);
    t.stopS = Integer.parseInt(p[at + 2]);
    t.mode = p[at + 3];
    t.modeChanges = Integer.parseInt(p[at + 4]);
    t.temp0 = p[at + 5].length() > 0 ? Double.parseDouble(p[at + 5]) : Double.NaN;
    t.temp1 = p[at + 6].length() > 0 ? Double.parseDouble(p[at + 6]) : Double.NaN;
    t.kwh0 = Integer.parseInt(p[at + 7]);
    t.kwh1 = Integer.parseInt(p[at + 8]);
    t.odo0 = Double.parseDouble(p[at + 9]);
    t.odo1 = Double.parseDouble(p[at + 10]);
  }
}
