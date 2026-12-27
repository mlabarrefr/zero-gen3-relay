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
  /** Monnaie par défaut : seule à avoir des prix proposés. */
  public static final String EUR = "EUR";

  private static final String[] CURRENCIES = {EUR, "GBP", "USD", "CHF"};

  /** Prix non renseigné (0.11.15) : le coût n'est pas calculé. */
  public static final double UNSET = -1;

  private String cur = EUR;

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
      t.cur = p.length > 10 ? currency(p[10]) : EUR;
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
            + capKwh
            + "|"
            + cur);
  }

  /** Code de monnaie connu ; exception sinon. */
  public static String currency(String v) {
    for (String c : CURRENCIES) {
      if (c.equals(v)) {
        return c;
      }
    }
    throw new IllegalArgumentException(Lang.tr("monnaie", "currency"));
  }

  /** Monnaie d'une charge d'après ses prix enregistrés (euro si rien n'est précisé). */
  public static String currencyOf(String described) {
    for (String c : CURRENCIES) {
      if (described.endsWith(" " + c)) {
        return c;
      }
    }
    return EUR;
  }

  /** Monnaie des prix (0.11.15) ; exception si le code est inconnu. */
  public void setCurrency(String v) {
    cur = currency(v);
  }

  /** Prix nécessaires au calcul du coût renseignés. */
  public boolean priced() {
    return hphc ? hp >= 0 && hc >= 0 : base >= 0;
  }

  /** Prix du kWh à appliquer (0 si les prix ne sont pas renseignés). */
  double price(boolean offPeak) {
    if (!priced()) {
      return 0;
    }
    return hphc ? (offPeak ? hc : hp) : base;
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

  /** Description enregistrée avec chaque charge (prix appliqués) ; vide sans prix. */
  public String describe() {
    if (!priced()) {
      return "";
    }
    String l =
        (lossPct > 0 ? String.format(Locale.ROOT, " +%.1f%%", lossPct) : "")
            + (EUR.equals(cur) ? "" : " " + cur);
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
    return "{\"cur\":\""
        + cur
        + "\",\"mode\":\""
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
