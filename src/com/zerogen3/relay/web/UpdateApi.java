package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ui.I18n;

/** Mise à jour de l'appli depuis la page (0.11.3) : état ; l'envoi passe par Router.upload. */
final class UpdateApi {
  /** Chemin de l'envoi du fichier APK. */
  static final String UPLOAD = "/api/update/upload";

  private final RelayService svc;

  UpdateApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.get(
        "/api/update",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, svc.update().json());
          }
        });
  }

  /** Envoi : refusé avant lecture si la mise à jour n'est pas possible. */
  WebServer.Resp receive(java.io.InputStream in, long len) {
    String no = svc.update().refusal();
    if (no == null) {
      svc.log(
          I18n.t(
                  "Mise à jour : fichier reçu depuis la page (",
                  "Update: file received from the page (")
              + (len >> 10)
              + I18n.t(" Ko)", " KB)"));
      no = svc.update().receive(in, len);
    }
    return no == null
        ? Json.msg(I18n.t("Confirmez sur l'écran du relais", "Confirm on the relay's screen"))
        : Json.error(409, no);
  }
}
