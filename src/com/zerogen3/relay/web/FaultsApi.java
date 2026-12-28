package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;

/**
 * Codes défaut de la moto (0.11.12) : GET, dernière lecture ; POST, nouvelle lecture ; /seen, liste
 * consultée.
 */
final class FaultsApi implements Route {
  private final RelayService svc;

  FaultsApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.any("/api/faults", this);
    r.any(
        "/api/faults/seen",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            if (q.post()) {
              svc.faults().seen();
            }
            return WebServer.Resp.json(200, svc.faults().json());
          }
        });
  }

  @Override
  public WebServer.Resp handle(Request q) {
    if (q.post() && !svc.faults().ask()) {
      return Json.error(
          409, "Moto non connectée : mettre le contact", "Bike not connected: turn the key on");
    }
    return WebServer.Resp.json(200, svc.faults().json());
  }
}
