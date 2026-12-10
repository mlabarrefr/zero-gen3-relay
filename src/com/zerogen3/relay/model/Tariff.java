package com.zerogen3.relay.model;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Prix du kWh (Java pur, testable) : prix unique, ou heures pleines / heures creuses avec 1 ou 2
 * plages d'heures creuses. Valeurs par défaut : tarif réglementé TTC de décembre 2026 (Base 3–6 kVA
 * 0,2001 ; HP 0,2142 ; HC 0,1589 €/kWh), plage 23:00–07:00. Pertes du chargeur (%) ajoutées à
 * l'énergie facturée ; capacité nominale de la batterie (kWh) utilisée tant qu'aucune charge n'est
 * mesurée. Le coût d'une charge est calculé pendant la charge avec les prix du moment, puis
 * enregistré : jamais recalculé.
 */
public final class Tariff {
  public boolean hphc;
  public double base = 0.2001, hp = 0.2142, hc = 0.1589, lossPct = 0, capKwh = 14.4;
  public int r1s = 23 * 60,
      r1e = 7 * 60,
      r2s = -1,
      r2e = -1; // minutes depuis minuit, -1 = plage absente

  public static Tariff load(Access.Store s) {
    Tariff t = new Tariff();
    String v = s.get("tariff");
    if (v == null) {
      return t;
    }
    try {
      String[] p = v.split("\\|");
      t.hphc = "hphc".equals(p[0]);
      t.base = Double.parseDouble(p[1]);
      t.hp = Double.parseDouble(p[2]);
      t.hc = Double.parseDouble(p[3]);
      t.r1s = Integer.parseInt(p[4]);
      t.r1e = Integer.parseInt(p[5]);
      t.r2s = Integer.parseInt(p[6]);
      t.r2e = Integer.parseInt(p[7]);
      t.lossPct = Double.parseDouble(p[8]);
      t.capKwh = Double.parseDouble(p[9]);
    } catch (Exception ignored) {
    }
    return t;
  }

  public void save(Access.Store s) {
    s.put(
        "tariff",
        (hphc ? "hphc" : "base")
            + "|"
            + base
            + "|"
            + hp
            + "|"
            + hc
            + "|"
            + r1s
            + "|"
            + r1e
            + "|"
            + r2s
            + "|"
            + r2e
            + "|"
            + lossPct
            + "|"
            + capKwh);
  }

  static boolean in(int m, int s, int e) {
    if (s < 0 || e < 0 || s == e) {
      return false;
    }
    return s < e ? m >= s && m < e : m >= s || m < e;
  }

  /** Heure creuse à cet instant (toujours faux en prix unique). */
  public boolean isHc(long at, TimeZone tz) {
    if (!hphc) {
      return false;
    }
    Calendar c = Calendar.getInstance(tz);
    c.setTimeInMillis(at);
    int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    return in(m, r1s, r1e) || in(m, r2s, r2e);
  }

  /** Description enregistrée avec chaque charge (prix appliqués). */
  public String describe() {
    String l = lossPct > 0 ? String.format(Locale.ROOT, " +%.1f%%", lossPct) : "";
    if (!hphc) {
      return String.format(Locale.ROOT, "Base %.4f", base) + l;
    }
    return String.format(
            Locale.ROOT,
            "HP %.4f HC %.4f (%s%s)",
            hp,
            hc,
            hm(r1s) + "-" + hm(r1e),
            r2s >= 0 ? " " + hm(r2s) + "-" + hm(r2e) : "")
        + l;
  }

  public static String hm(int m) {
    return m < 0 ? "" : String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60);
  }

  public static int parseHm(String v) {
    if (v == null || v.trim().isEmpty()) {
      return -1;
    }
    String[] p = v.trim().split(":");
    int h = Integer.parseInt(p[0]), m = p.length > 1 ? Integer.parseInt(p[1]) : 0;
    if (h < 0 || h > 24 || m < 0 || m > 59) {
      throw new IllegalArgumentException("heure");
    }
    return (h % 24) * 60 + m;
  }

  public String toJson() {
    return "{\"mode\":\""
        + (hphc ? "hphc" : "base")
        + "\",\"base\":"
        + base
        + ",\"hp\":"
        + hp
        + ",\"hc\":"
        + hc
        + ",\"r1s\":\""
        + hm(r1s)
        + "\",\"r1e\":\""
        + hm(r1e)
        + "\",\"r2s\":\""
        + hm(r2s)
        + "\",\"r2e\":\""
        + hm(r2e)
        + "\",\"loss\":"
        + lossPct
        + ",\"cap\":"
        + capKwh
        + "}";
  }
}
