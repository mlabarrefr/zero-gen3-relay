package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.CounterCapacity;
import com.zerogen3.relay.model.Journal;
import com.zerogen3.relay.model.Tariff;
import com.zerogen3.relay.service.BikeRecorder;
import com.zerogen3.relay.ui.I18n;
import java.util.Locale;
import java.util.Map;

/** Journaux (trajets, charges), prix du kWh, capture des octets inconnus. */
final class LogsApi {
  static final double MAX_PRICE = 5;
  static final double MAX_LOSS = 50;
  static final double MIN_CAP = 1;
  static final double MAX_CAP = 50;

  private final RelayService svc;

  LogsApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.get(
        "/api/journal",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, journalJson());
          }
        });
    r.post(
        "/api/journal/clear",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return clear(q.params.get("which"));
          }
        });
    registerTrips(r);
    r.get(
        "/api/tariff",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, rec().tariff().toJson());
          }
        });
    r.post(
        "/api/tariff",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return saveTariff(q.params);
          }
        });
    registerCapture(r);
  }

  private void registerCapture(Router r) {
    r.get(
        "/api/capture",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return new WebServer.Resp(200, "text/csv; charset=utf-8", rec().capture().csv());
          }
        });
    r.post(
        "/api/capture/clear",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            rec().capture().clear();
            svc.log(
                I18n.t("Capture des octets inconnus : effacée", "Unknown bytes capture: cleared"));
            return Json.ok();
          }
        });
  }

  private BikeRecorder rec() {
    return svc.recorder();
  }

  /** Prix unique ou HP/HC (2 plages au plus), pertes, capacité nominale. Erreur si hors bornes. */
  private WebServer.Resp saveTariff(Map<String, String> p) {
    Tariff t = rec().tariff();
    try {
      if (p.containsKey("cur")) {
        t.setCurrency(p.get("cur"));
      }
      t.hphc = "hphc".equals(p.get("mode"));
      t.base = price(p.get("base"), t.base);
      t.hp = price(p.get("hp"), t.hp);
      t.hc = price(p.get("hc"), t.hc);
      ranges(t, p);
      if (p.containsKey("loss")) {
        t.lossPct = bounded(p.get("loss"), 0, MAX_LOSS, I18n.t("pertes", "losses"));
      }
      if (p.containsKey("cap")) {
        t.capKwh = bounded(p.get("cap"), MIN_CAP, MAX_CAP, I18n.t("capacité", "capacity"));
      }
    } catch (Exception e) {
      return Json.error(400, I18n.t("valeur incorrecte : ", "invalid value: ") + e.getMessage());
    }
    rec().saveTariff(t);
    return WebServer.Resp.json(200, t.toJson());
  }

  private static void ranges(Tariff t, Map<String, String> p) {
    if (p.containsKey("r1s")) {
      t.r1s = Tariff.parseHm(p.get("r1s"));
      t.r1e = Tariff.parseHm(p.get("r1e"));
      t.r2s = Tariff.parseHm(p.get("r2s"));
      t.r2e = Tariff.parseHm(p.get("r2e"));
    }
    if (t.hphc && (t.r1s < 0 || t.r1e < 0)) {
      throw new IllegalArgumentException(I18n.t("plage 1", "slot 1"));
    }
    if ((t.r2s < 0) != (t.r2e < 0)) {
      throw new IllegalArgumentException(I18n.t("plage 2", "slot 2"));
    }
  }

  private static double bounded(String v, double min, double max, String what) {
    double x = Double.parseDouble(v.replace(',', '.'));
    if (x < min || x > max) {
      throw new IllegalArgumentException(what);
    }
    return x;
  }

  private static double price(String v, double d) {
    if (v != null && v.trim().isEmpty()) {
      return Tariff.UNSET;
    }
    return v == null ? d : bounded(v, 0, MAX_PRICE, I18n.t("prix", "price"));
  }

  /** Suppression d'un trajet (0.10.4). */
  private void registerTrips(Router r) {
    r.post(
        "/api/journal/trip/delete",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return deleteTrip(q.params.get("start"));
          }
        });
  }

  private WebServer.Resp deleteTrip(String start) {
    long at;
    try {
      at = Long.parseLong(start == null ? "" : start);
    } catch (NumberFormatException e) {
      return WebServer.Resp.json(400, "{\"error\":\"trajet inconnu\"}");
    }
    if (!rec().journal().removeTrip(at)) {
      return WebServer.Resp.json(404, "{\"error\":\"trajet introuvable\"}");
    }
    rec().forgetTrace(at);
    svc.log(I18n.t("Journal : un trajet supprimé", "Logs: one trip deleted"));
    return WebServer.Resp.json(200, journalJson());
  }

  /** Effacement d'un journal ; les traces GPS partent avec les trajets (0.11.1). */
  private WebServer.Resp clear(String w) {
    rec().journal().clear(w);
    if ("trips".equals(w)) {
      rec().forgetTraces();
    }
    svc.log(I18n.t("Journal effacé : ", "Log cleared: ") + clearedName(w));
    return WebServer.Resp.json(200, journalJson());
  }

  private static String clearedName(String w) {
    return "charges".equals(w)
        ? "charges"
        : "perfs".equals(w) ? I18n.t("performances", "performance") : I18n.t("trajets", "trips");
  }

  /** Charges et trajets enregistrés, capacité mesurée et nominale. */
  private String journalJson() {
    Journal journal = rec().journal();
    StringBuilder s = new StringBuilder("{\"charges\":[");
    boolean first = true;
    for (Journal.Charge c : journal.charges()) {
      if (!first) {
        s.append(',');
      }
      first = false;
      charge(s, c);
    }
    s.append("],\"trips\":[");
    first = true;
    for (Journal.Trip t : journal.trips()) {
      if (!first) {
        s.append(',');
      }
      first = false;
      trip(s, t, rec().hasTrace(t.start));
    }
    s.append(']');
    perfs(s, journal);
    guided(s, journal);
    int[] n = new int[1];
    double cap = journal.capacity(n);
    return s.append(",\"capMeasured\":")
        .append(String.format(Locale.ROOT, "%.2f", cap))
        .append(",\"capN\":")
        .append(n[0])
        .append(",\"capNominal\":")
        .append(rec().tariff().capKwh)
        .append(",\"capUsed\":")
        .append(String.format(Locale.ROOT, "%.2f", journal.capacityUsed()))
        .append(counter(CounterCapacity.of(journal.trips())))
        .append('}')
        .toString();
  }

  /** Trajets guidés (0.11.7) : début, minutes prévues par Maps, km, minutes réelles, arrivée. */
  private static void guided(StringBuilder s, Journal journal) {
    s.append(",\"guided\":[");
    boolean first = true;
    for (long[] g : journal.guided()) {
      String one =
          String.format(Locale.ROOT, "[%d,%d,%.1f,%d,%d]", g[0], g[1], g[2] / 10.0, g[3], g[4]);
      s.append(first ? "" : ",").append(one);
      first = false;
    }
    s.append(']');
  }

  /** Essais de performance (0.11.0) : temps par seuil (null si non atteint), unité, mode. */
  private static void perfs(StringBuilder s, Journal journal) {
    s.append(",\"perfs\":[");
    boolean first = true;
    for (Journal.Perf p : journal.perfs()) {
      s.append(first ? "{" : ",{");
      first = false;
      BikeState.kv(s, "at", p.at);
      BikeState.kv(s, "type", p.type);
      BikeState.kv(s, "unit", p.unit);
      BikeState.kv(s, "mode", p.mode);
      BikeState.kv(s, "soc", p.soc);
      s.append("\"t\":[");
      for (int i = 0; i < p.times.length; i++) {
        s.append(i > 0 ? "," : "").append(num3(p.times[i]));
      }
      s.append("],\"vmax\":")
          .append(num3(p.vmaxKmh))
          .append(",\"g\":")
          .append(num3(p.maxG))
          .append(",\"temp\":")
          .append(num3(p.tempC))
          .append('}');
    }
    s.append(']');
  }

  private static String num3(double v) {
    return Double.isNaN(v) || v < 0 ? "null" : String.format(Locale.ROOT, "%.3f", v);
  }

  /** Capacité d'après le compteur d'énergie de la moto (0.10.4). */
  private static String counter(CounterCapacity c) {
    return String.format(
        Locale.ROOT,
        ",\"capCounter\":%.2f,\"capCounterMargin\":%.1f,\"capCounterPct\":%d,"
            + "\"capCounterTrips\":%d,\"capCounterOk\":%b",
        c.capKwh(),
        c.marginPct(),
        c.pct(),
        c.trips(),
        c.settled());
  }

  private static void charge(StringBuilder s, Journal.Charge c) {
    s.append("{\"at\":")
        .append(c.at)
        .append(",\"from\":")
        .append(c.from)
        .append(",\"to\":")
        .append(c.to)
        .append(",\"min\":")
        .append(c.durMin)
        .append(",\"exact\":")
        .append(c.exact)
        .append(
            String.format(
                Locale.ROOT,
                ",\"kwhHp\":%.3f,\"kwhHc\":%.3f,\"cost\":%.4f",
                c.kwhHp,
                c.kwhHc,
                c.cost))
        .append(",\"complete\":")
        .append(c.complete)
        .append(",\"tariff\":")
        .append(BikeState.q(c.tariff))
        .append(",\"cur\":")
        .append(BikeState.q(Tariff.currencyOf(c.tariff)))
        .append(",\"powerMaxW\":")
        .append(c.powerMaxW)
        .append(",\"dur80\":")
        .append(c.dur80Min)
        .append(",\"tempC\":")
        .append(num(c.tempC))
        .append('}');
  }

  private static void trip(StringBuilder s, Journal.Trip t, boolean trace) {
    String temp = Double.isNaN(t.tempC) ? "null" : String.format(Locale.ROOT, "%.1f", t.tempC);
    s.append("{\"start\":")
        .append(t.start)
        .append(",\"end\":")
        .append(t.end)
        .append(",\"km\":")
        .append(String.format(Locale.ROOT, "%.1f", t.km))
        .append(",\"from\":")
        .append(t.from)
        .append(",\"to\":")
        .append(t.to)
        .append(",\"min\":")
        .append(t.min)
        .append(",\"temp\":")
        .append(temp)
        .append(",\"ok\":")
        .append(t.ok)
        .append(",\"used\":")
        .append(t.usable())
        .append(",\"whKm\":")
        .append(t.whKm >= 0 ? String.valueOf(t.whKm) : "null");
    extra(s, t);
    power(s, t);
    weather(s, t);
    s.append(",\"trace\":").append(trace).append('}');
  }

  /** Valeurs ajoutées en 0.10.4 (null pour les trajets plus anciens). */
  private static void extra(StringBuilder s, Journal.Trip t) {
    if (t.vmax < 0) {
      return;
    }
    s.append(",\"vmax\":")
        .append(t.vmax)
        .append(",\"movingS\":")
        .append(t.movingS)
        .append(",\"stopS\":")
        .append(t.stopS)
        .append(",\"mode\":")
        .append(BikeState.q(t.mode))
        .append(",\"modeChanges\":")
        .append(t.modeChanges)
        .append(",\"temp0\":")
        .append(num(t.temp0))
        .append(",\"temp1\":")
        .append(num(t.temp1))
        .append(",\"kwh0\":")
        .append(t.kwh0)
        .append(",\"kwh1\":")
        .append(t.kwh1)
        .append(",\"odo0\":")
        .append(num(t.odo0 < 0 ? Double.NaN : t.odo0))
        .append(",\"odo1\":")
        .append(num(t.odo1 < 0 ? Double.NaN : t.odo1));
  }

  private static String num(double v) {
    return Double.isNaN(v) ? "null" : String.format(Locale.ROOT, "%.1f", v);
  }

  /** Énergie consommée et récupérée (kWh), puissance et couple max (trajets depuis la 0.11.1). */
  private static void power(StringBuilder s, Journal.Trip t) {
    if (Double.isNaN(t.kwhOut)) {
      return;
    }
    s.append(String.format(Locale.ROOT, ",\"kwhOut\":%.3f,\"kwhIn\":%.3f", t.kwhOut, t.kwhIn))
        .append(",\"powerMax\":")
        .append(t.powerMax)
        .append(",\"torqueMax\":")
        .append(t.torqueMax);
    if (t.coveredS >= 0) {
      s.append(",\"coveredS\":").append(t.coveredS);
    }
  }

  /** Pluie (mm, mm/h), vent (km/h, °), vent de face ou de dos (km/h) ; trajets depuis la 0.11.7. */
  private static void weather(StringBuilder s, Journal.Trip t) {
    if (Double.isNaN(t.rainMm)) {
      return;
    }
    s.append(",\"rainMm\":")
        .append(num(t.rainMm))
        .append(",\"rainMax\":")
        .append(num(t.rainMax))
        .append(",\"windKmh\":")
        .append(t.windKmh)
        .append(",\"windDir\":")
        .append(t.windDir)
        .append(",\"windHead\":")
        .append(num(t.windHead));
  }
}
