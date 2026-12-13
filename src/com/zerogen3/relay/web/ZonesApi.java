package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.ui.I18n;

/** Zones hors ligne de limites de vitesse (0.9.33) : liste, propositions, ajout, suppression. */
final class ZonesApi {
  private final RelayService svc;

  ZonesApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    gf(r);
    r.get(
        "/api/zones",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, svc.zones().json());
          }
        });
    r.post(
        "/api/zones/near",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return near(q);
          }
        });
    r.post(
        "/api/zones/add",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return Json.msg(svc.zones().want(q.param("code", ""), q.param("name", "")));
          }
        });
    r.post(
        "/api/zones/delete",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return Json.msg(svc.zones().drop(q.param("code", "")));
          }
        });
  }

  /** Geofabrik (0.9.37) : région, téléchargement par le relais, annulation. */
  private void gf(Router r) {
    r.post(
        "/api/zones/gf/find",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return gfFind(q);
          }
        });
    r.post(
        "/api/zones/gf/download",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return Json.msg(
                svc.zones()
                    .geofabrik()
                    .download(q.param("url", ""), q.param("id", ""), q.param("name", "")));
          }
        });
    r.post(
        "/api/zones/gf/cancel",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return Json.msg(svc.zones().geofabrik().cancel());
          }
        });
  }

  private WebServer.Resp gfFind(Request q) {
    double[] p = position(q);
    if (p.length < 2) {
      return Json.error(400, "position inconnue : réessayer dehors ou avec la localisation");
    }
    try {
      return WebServer.Resp.json(200, svc.zones().geofabrik().find(p[0], p[1]));
    } catch (Exception e) {
      svc.log("Geofabrik : région non trouvée (" + e.getMessage() + ")");
      return Json.error(502, I18n.t("Geofabrik : ", "Geofabrik: ") + e.getMessage());
    }
  }

  /** Position de l'iPhone si envoyée, sinon celle du relais (jamais journalisée). */
  private WebServer.Resp near(Request q) {
    double[] p = position(q);
    if (p.length < 2) {
      return Json.error(400, "position inconnue : réessayer dehors ou avec la localisation");
    }
    try {
      return WebServer.Resp.json(200, svc.zones().near(p[0], p[1]));
    } catch (Exception e) {
      // détail serveur par serveur au journal, message court sur la page (0.9.36)
      svc.log("Zones autour de moi : échec Overpass (" + e.getMessage() + ")");
      return Json.error(
          502,
          I18n.t(
              "Overpass indisponible : réessayez plus tard (détail dans le journal du relais)",
              "Overpass unavailable: try again later (details in the relay log)"));
    }
  }

  private double[] position(Request q) {
    double[] p = sent(q.param("lat", ""), q.param("lon", ""));
    if (p.length == 2) {
      return p;
    }
    BikeState st = svc.state();
    double[] r = svc.location().current(st, System.currentTimeMillis(), false);
    return r == null ? new double[0] : r;
  }

  /** Position envoyée par l'iPhone ; tableau vide si absente ou fausse. */
  static double[] sent(String lat, String lon) {
    if (!lat.matches("^-?\\d{1,3}(\\.\\d+)?$") || !lon.matches("^-?\\d{1,3}(\\.\\d+)?$")) {
      return new double[0];
    }
    double la = Double.parseDouble(lat);
    double lo = Double.parseDouble(lon);
    return Math.abs(la) <= 90 && Math.abs(lo) <= 180 ? new double[] {la, lo} : new double[0];
  }
}
