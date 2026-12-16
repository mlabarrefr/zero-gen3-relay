package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;

/** Mesure de performance (0.11.0) : démarrage (type, nombre d'essais ou durée), arrêt. */
final class PerfApi {
  static final int MAX_RUNS = 10;
  static final int MAX_MIN = 20;

  private final RelayService svc;

  PerfApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.post(
        "/api/perf/start",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return start(q);
          }
        });
    r.post(
        "/api/perf/stop",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            svc.perf().stop(I18n.t("arrêt demandé", "stopped by the user"));
            return Json.ok();
          }
        });
  }

  /** type = dep ; runs = 1 à 10, ou min = 1 à 20 si runs = 0. */
  private WebServer.Resp start(Request q) {
    int runs = Json.num(q.params.get("runs"), 0);
    int min = Json.num(q.params.get("min"), 0);
    boolean byRuns = runs >= 1 && runs <= MAX_RUNS;
    boolean byMin = runs == 0 && min >= 1 && min <= MAX_MIN;
    if (!byRuns && !byMin) {
      return Json.error(
          400, I18n.t("Nombre d'essais ou durée invalide", "Invalid runs or duration"));
    }
    String no = svc.perf().start(q.param("type", ""), byRuns ? runs : 0, byRuns ? 0 : min);
    return no == null ? Json.ok() : Json.error(409, no);
  }
}
