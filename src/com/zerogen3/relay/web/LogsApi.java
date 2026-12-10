package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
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
            String w = q.params.get("which");
            rec().journal().clear(w);
            svc.log("Journal effacé : " + ("charges".equals(w) ? "charges" : "trajets"));
            return WebServer.Resp.json(200, journalJson());
          }
        });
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
            svc.log("Capture des octets inconnus : effacée");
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
      t.hphc = "hphc".equals(p.get("mode"));
      t.base = price(p.get("base"), t.base);
      t.hp = price(p.get("hp"), t.hp);
      t.hc = price(p.get("hc"), t.hc);
      ranges(t, p);
      if (p.containsKey("loss")) {
        t.lossPct = bounded(p.get("loss"), 0, MAX_LOSS, "pertes");
      }
      if (p.containsKey("cap")) {
        t.capKwh = bounded(p.get("cap"), MIN_CAP, MAX_CAP, "capacité");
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
      throw new IllegalArgumentException("plage 1");
    }
    if ((t.r2s < 0) != (t.r2e < 0)) {
      throw new IllegalArgumentException("plage 2");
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
    return v == null ? d : bounded(v, 0, MAX_PRICE, "prix");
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
      trip(s, t);
    }
    int[] n = new int[1];
    double cap = journal.capacity(n);
    return s.append("],\"capMeasured\":")
        .append(String.format(Locale.ROOT, "%.2f", cap))
        .append(",\"capN\":")
        .append(n[0])
        .append(",\"capNominal\":")
        .append(rec().tariff().capKwh)
        .append('}')
        .toString();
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
        .append('}');
  }

  private static void trip(StringBuilder s, Journal.Trip t) {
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
        .append(t.whKm >= 0 ? String.valueOf(t.whKm) : "null")
        .append('}');
  }
}
