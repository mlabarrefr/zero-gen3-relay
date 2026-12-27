package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Recovery;
import com.zerogen3.relay.ui.I18n;

/** Code de secours (0.11.9) : état, et choix unique depuis la page associée. */
final class RecoveryApi {
  private final RelayService svc;

  RecoveryApi(RelayService svc) {
    this.svc = svc;
  }

  private com.zerogen3.relay.model.Access.Store store() {
    return RelayService.prefsStore(svc);
  }

  void register(Router r) {
    r.get(
        "/api/recovery",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(
                200,
                "{\"set\":" + Recovery.isSet(store()) + ",\"at\":" + Recovery.setAt(store()) + "}");
          }
        });
    r.post(
        "/api/recovery",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            String no = Recovery.set(store(), q.params.get("code"), System.currentTimeMillis());
            if (no != null) {
              return Json.error(409, no);
            }
            svc.log(
                I18n.t(
                    "Code de secours choisi depuis la page (définitif)",
                    "Recovery code chosen from the page (final)"));
            return Json.msg(I18n.t("Code de secours enregistré", "Recovery code saved"));
          }
        });
  }
}
