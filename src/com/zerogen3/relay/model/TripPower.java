package com.zerogen3.relay.model;

import java.util.Locale;

/**
 * Énergie et effort d'un trajet (0.11.1), d'après la trame live (relevée toutes les 5 s) :
 * puissance (octets 16-17, kW, négative en régénération) cumulée en énergie consommée et
 * récupérée, puissance et couple (octets 18-21, N·m) maximum. Un pic plus court qu'un relevé peut
 * être manqué.
 */
public final class TripPower {
  /** Écart au-delà duquel deux relevés ne sont pas cumulés (trames manquées). */
  static final long MAX_GAP_MS = 15000;

  private double kwhOut;
  private double kwhIn;
  private int powerMax = Integer.MIN_VALUE;
  private int torqueMax = Integer.MIN_VALUE;
  private long lastAt;
  private int lastKw;
  private boolean seen;

  void reset() {
    kwhOut = 0;
    kwhIn = 0;
    powerMax = Integer.MIN_VALUE;
    torqueMax = Integer.MIN_VALUE;
    lastAt = 0;
    lastKw = 0;
    seen = false;
  }

  /** Relevé : puissance (kW) et couple (N·m) à l'instant now (ms). */
  void sample(long now, int kw, int nm) {
    if (lastAt > 0 && now > lastAt && now - lastAt <= MAX_GAP_MS) {
      double kwh = lastKw * (now - lastAt) / 3600000.0;
      if (kwh >= 0) {
        kwhOut += kwh;
      } else {
        kwhIn -= kwh;
      }
    }
    lastAt = now;
    lastKw = kw;
    powerMax = Math.max(powerMax, kw);
    torqueMax = Math.max(torqueMax, nm);
    seen = true;
  }

  /** Champs ajoutés à la ligne du trajet (après ceux de TripStats), séparés par « | ». */
  String line() {
    if (!seen) {
      return "|||||";
    }
    return String.format(
        Locale.ROOT, "|%.3f|%.3f|%d|%d|", kwhOut, kwhIn, powerMax, Math.max(0, torqueMax));
  }

  /** Lit les champs ajoutés (trajets enregistrés à partir de la 0.11.1) ; sinon rien. */
  static void read(Journal.Trip t, String[] p, int at) {
    if (p.length < at + 4 || p[at].length() == 0) {
      return;
    }
    t.kwhOut = Double.parseDouble(p[at]);
    t.kwhIn = Double.parseDouble(p[at + 1]);
    t.powerMax = Integer.parseInt(p[at + 2]);
    t.torqueMax = Integer.parseInt(p[at + 3]);
  }
}
