package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ble.Proto;

/**
 * Trajets (0.11.1) : enregistrer le trajet en cours quand l'enregistrement automatique est coupé,
 * exporter la trace GPS d'un trajet (GPX).
 */
final class TripsApi {
  private final RelayService svc;

  TripsApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.post(
        "/api/journal/trip/record",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return record();
          }
        });
    r.get(
        "/api/journal/trace",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return trace(q.params.get("start"));
          }
        });
  }

  private WebServer.Resp record() {
    if (!svc.recorder().journal().recordNow(System.currentTimeMillis())) {
      return Json.error(409, "Contact coupé, ou trajet déjà enregistré");
    }
    svc.log("Trajet : enregistrement demandé depuis la page");
    return Json.ok();
  }

  private WebServer.Resp trace(String start) {
    long at;
    try {
      at = Long.parseLong(start == null ? "" : start);
    } catch (NumberFormatException e) {
      return Json.error(400, "trajet inconnu");
    }
    String gpx = svc.recorder().traceGpx(at);
    if (gpx == null) {
      return Json.error(404, "pas de trace pour ce trajet");
    }
    return new WebServer.Resp(200, "application/gpx+xml; charset=utf-8", gpx.getBytes(Proto.UTF8));
  }
}
