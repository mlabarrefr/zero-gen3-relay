package com.zerogen3.relay.model;

/**
 * Suivi des charges (Java pur, testable) : à partir des trames d'état de la moto (branchée, en
 * charge, %), mémorise la dernière charge. Charge vue par le relais : heure de fin exacte (dernier
 * arrêt de la charge avant le débranchement). Charge manquée (relais déconnecté) : « constatée » au
 * débranchement suivant grâce à la hausse du % (3 points au moins).
 */
public final class ChargeLog {
  public static final class Last {
    public long at, durMs;
    public int from, to;
    public boolean exact;
    public double kwhHp, kwhHc, cost;
    public boolean complete;
    public String tariff = "";
    /** Puissance max (W, -1 si inconnue) et temps de charge jusqu'à 80 % (ms, -1) (0.11.1). */
    public int powerMaxW = -1;
    public long dur80Ms = -1;

    /** Relit la dernière charge enregistrée (null si absente ou illisible). */
    static Last parse(String v, String x) {
      if (v == null) {
        return null;
      }
      try {
        String[] p = v.split(",", -1);
        Last l = new Last();
        l.at = Long.parseLong(p[0]);
        l.from = Integer.parseInt(p[1]);
        l.to = Integer.parseInt(p[2]);
        l.exact = "1".equals(p[3]);
        l.durMs = p.length > 4 ? Long.parseLong(p[4]) : 0;
        if (p.length > 9) {
          l.kwhHp = Long.parseLong(p[5]) / 1e6;
          l.kwhHc = Long.parseLong(p[6]) / 1e6;
          l.cost = Long.parseLong(p[7]) / 1e6;
          l.complete = "1".equals(p[8]);
          l.tariff = p[9];
        }
        String[] e = x == null ? new String[0] : x.split(",", -1);
        if (e.length >= 2) { // puissance max et temps jusqu'à 80 % (0.11.1)
          l.powerMaxW = Integer.parseInt(e[0]);
          l.dur80Ms = Long.parseLong(e[1]);
        }
        return l;
      } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
        return null;
      }
    }
  } // durMs : temps de charge réel, pauses exclues (0 si inconnu)

  /** Écart maximal entre deux relevés suivis (ms). */
  static final long GAP_MS = 30000;

  /** Lien moto et USB coupés : délai avant clôture (ms), sauf cible atteinte avant ce délai. */
  static final long LOST_MS = 60000;

  private final Access.Store store;

  public ChargeLog(Access.Store store) {
    this.store = store;
  }

  private long num(String k, long d) {
    try {
      String v = store.get(k);
      return v == null ? d : Long.parseLong(v);
    } catch (Exception e) {
      return d;
    }
  }

  private void put(String k, long v) {
    String s = Long.toString(v);
    if (!s.equals(store.get(k))) {
      store.put(k, s);
    }
  }

  public synchronized void update(boolean plugged, boolean charging, int soc, long now) {
    update(plugged, charging, soc, now, 0, null, null);
  }

  /**
   * powerW : puissance de charge lue sur la moto ; énergie additionnée entre deux relevés (30 s
   * d'écart au plus, sinon mesure incomplète), classée HP ou HC et chiffrée avec les prix du moment
   * (tariff), pertes du chargeur comprises.
   */
  public synchronized void update(
      boolean plugged,
      boolean charging,
      int soc,
      long now,
      int powerW,
      Tariff tariff,
      java.util.TimeZone tz) {
    if (soc < 0 || soc > 100) {
      return;
    }
    boolean active = num("cl.active", 0) == 1;
    long seen = num("cl.seenSoc", -1);
    if (!active && charging) { // début de charge
      put("cl.active", 1);
      put("cl.from", seen >= 0 && seen < soc ? seen : soc);
      put("cl.endAt", 0);
      put("cl.to", soc);
      put("cl.dur", 0);
      put("cl.since", now);
      put("cl.lastC", now);
      put("cl.tgtAt", 0);
      put("cl.lostAt", 0);
      put("cl.mwhHp", 0);
      put("cl.mwhHc", 0);
      put("cl.ucost", 0);
      put("cl.lastS", now);
      put("cl.gap", seen >= 0 && seen < soc ? 1 : 0); // début de charge non vu : énergie incomplète
      put("cl.pMax", -1);
      put("cl.d80", num("cl.from", soc) >= 80 ? 0 : -1); // 0 : charge commencée au-delà de 80 %
      if (tariff != null) {
        store.put("cl.tar", tariff.describe());
      }
      return;
    }
    if (active) {
      if (charging) {
        put("cl.endAt", 0);
        put("cl.to", soc);
        put("cl.lastC", now);
        if (num("cl.since", 0) == 0) {
          put("cl.since", now);
        }
        energy(now, powerW, tariff, tz);
        reach80(soc, now);
        return;
      }
      pause(now);
      put("cl.lastS", 0);
      if (plugged) {
        if (num("cl.endAt", 0) == 0) {
          put("cl.endAt", periodEnd(now)); // pas l'heure d'une reconnexion tardive
        }
        put("cl.to", soc);
        return;
      }
      close(now, soc); // débranchée : charge terminée
      return;
    }
    if (!plugged) {
      if (seen >= 0 && soc >= seen + 3) {
        store.put("cl.lastX", "-1,-1");
        save(now, (int) seen, soc, false, 0, 0, 0, 0, false, ""); // charge faite sans le relais
      }
      put("cl.seenSoc", soc);
    }
  }

  /** Charge en cours : {% de départ, 1 si début non vu} ; null hors charge. */
  public synchronized int[] current() {
    return num("cl.active", 0) == 1
        ? new int[] {(int) num("cl.from", -1), (int) num("cl.gap", 0)}
        : null;
  }

  /** Clôt la charge en cours (heure de fin : arrêt de la charge, sinon dernière trame). */
  private void close(long now, int soc) {
    pause(now);
    put("cl.lastS", 0);
    store.put("cl.lastX", num("cl.pMax", -1) + "," + num("cl.d80", -1));
    long end = num("cl.endAt", 0);
    save(
        end > 0 ? end : periodEnd(now),
        (int) num("cl.from", soc),
        (int) Math.max(num("cl.to", soc), soc),
        true,
        num("cl.dur", 0),
        num("cl.mwhHp", 0),
        num("cl.mwhHc", 0),
        num("cl.ucost", 0),
        num("cl.gap", 0) == 0 && num("cl.mwhHp", 0) + num("cl.mwhHc", 0) > 0,
        store.get("cl.tar"));
    put("cl.active", 0);
    put("cl.seenSoc", Math.max(num("cl.to", soc), soc));
  }

  /** Charge cible lue sur la moto (%, -1 inconnue) : note l'heure où elle est atteinte. */
  public synchronized void target(int target, int soc, long now) {
    if (num("cl.active", 0) == 1 && target > 0 && soc >= target && num("cl.tgtAt", 0) == 0) {
      put("cl.tgtAt", now);
    }
  }

  /**
   * Lien moto et USB du relais (0.11.10) : tous deux coupés pendant une charge, la moto a arrêté
   * la charge en restant branchée (débrancher demande le contact). Clôture immédiate si la cible
   * est atteinte depuis 1 min au moins, sinon après 1 min de coupure. Vrai si la charge est close.
   */
  public synchronized boolean offline(boolean link, boolean usb, long now) {
    if (num("cl.active", 0) != 1 || link || usb) {
      if (num("cl.lostAt", 0) != 0) {
        put("cl.lostAt", 0);
      }
      return false;
    }
    long lost = num("cl.lostAt", 0);
    if (lost == 0) {
      lost = now;
      put("cl.lostAt", now);
    }
    long tgt = num("cl.tgtAt", 0);
    boolean atTarget = tgt > 0 && lost - tgt >= LOST_MS;
    if (!atTarget && now - lost < LOST_MS) {
      return false;
    }
    close(num("cl.lastC", now), (int) num("cl.to", 0)); // fin : dernière trame « en charge »
    return true;
  }

  /** Premier passage à 80 % : temps de charge écoulé (pauses exclues). */
  private void reach80(int soc, long now) {
    if (soc < 80 || num("cl.d80", -1) >= 0) {
      return;
    }
    long since = num("cl.since", 0);
    put("cl.d80", num("cl.dur", 0) + (since > 0 ? Math.max(0, now - since) : 0));
  }

  /**
   * Fin réelle d'une période de charge : maintenant si la dernière trame « en charge » est récente,
   * sinon l'heure de cette trame (les heures sans relevé ne comptent pas, 0.11.10).
   */
  private long periodEnd(long now) {
    long c = num("cl.lastC", 0);
    return c > 0 && now - c > GAP_MS ? c : now;
  }

  /** Fin d'une période de charge : sa durée s'ajoute au temps de charge. */
  private void pause(long now) {
    long since = num("cl.since", 0);
    if (since > 0) {
      put("cl.dur", num("cl.dur", 0) + Math.max(0, periodEnd(now) - since));
      put("cl.since", 0);
    }
  }

  /** Énergie depuis le relevé précédent (mWh) et coût (millionièmes d'euro). */
  private void energy(long now, int powerW, Tariff t, java.util.TimeZone tz) {
    if (powerW > num("cl.pMax", -1)) {
      put("cl.pMax", powerW); // puissance max, même relevée seule (0.11.1)
    }
    long last = num("cl.lastS", 0);
    if (last > 0) {
      long dt = now - last;
      if (dt > GAP_MS) {
        put("cl.gap", 1);
      } else if (dt > 0 && powerW > 0) {
        long mwh = Math.round(powerW * (double) dt / 3600.0);
        boolean hcNow =
            t != null && t.isHc(now - dt / 2, tz != null ? tz : java.util.TimeZone.getDefault());
        put(hcNow ? "cl.mwhHc" : "cl.mwhHp", num(hcNow ? "cl.mwhHc" : "cl.mwhHp", 0) + mwh);
        if (t != null) {
          double price = t.hphc ? (hcNow ? t.hc : t.hp) : t.base;
          put("cl.ucost", num("cl.ucost", 0) + Math.round(mwh * price * (1 + t.lossPct / 100.0)));
          store.put("cl.tar", t.describe());
        }
      }
    }
    put("cl.lastS", now);
  }

  private void save(
      long at,
      int from,
      int to,
      boolean exact,
      long dur,
      long mwhHp,
      long mwhHc,
      long ucost,
      boolean complete,
      String tar) {
    store.put(
        "cl.last",
        at
            + ","
            + from
            + ","
            + to
            + ","
            + (exact ? 1 : 0)
            + ","
            + dur
            + ","
            + mwhHp
            + ","
            + mwhHc
            + ","
            + ucost
            + ","
            + (complete ? 1 : 0)
            + ","
            + (tar == null ? "" : tar.replace(",", " ")));
  }

  public synchronized Last last() {
    return Last.parse(store.get("cl.last"), store.get("cl.lastX"));
  }
}
