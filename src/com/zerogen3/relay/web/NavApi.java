package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.DashLetters;
import com.zerogen3.relay.model.Lang;
import com.zerogen3.relay.model.SpeedLimit;
import com.zerogen3.relay.service.AddressSearch;
import com.zerogen3.relay.service.MapsBridge;
import com.zerogen3.relay.ui.I18n;

/** Guidage : recherche d'adresse, envoi à Maps, arrêt, test d'affichage, destinations récentes. */
final class NavApi {
  static final int MIN_QUERY = 3;
  static final int MAX_QUERY = 200;
  static final int TEST_DIST_M = 250;
  static final int TEST_DEST_M = 3000;
  static final int TEST_LIMIT = 50;
  static final long TEST_ETA_MS = 10 * 60000L;

  private final RelayService svc;

  NavApi(RelayService svc) {
    this.svc = svc;
  }

  void register(Router r) {
    r.post(
        "/api/geocode",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return geocode(q.params.get("q"), "1".equals(q.params.get("wide")));
          }
        });
    r.post(
        "/api/navigate",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return navigate(q);
          }
        });
    r.post(
        "/api/nav/stop",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            String[] res = svc.maps().stop();
            return WebServer.Resp.json(
                200,
                "{\"ok\":true,\"result\":\""
                    + res[0]
                    + "\",\"action\":\""
                    + res[1].replace("\"", "'")
                    + "\"}");
          }
        });
    registerTools(r);
    registerHistory(r);
  }

  private void registerTools(Router r) {
    r.post(
        "/api/nav/test",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return test(Json.num(q.params.get("maneuver"), 1), q.params.get("letters"));
          }
        });
    r.post(
        "/api/nav/capture",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            int n = svc.maps().captureNotifs(); // diagnostic : notifications Maps dans le journal
            return WebServer.Resp.json(200, "{\"ok\":true,\"lines\":" + n + "}");
          }
        });
  }

  private void registerHistory(Router r) {
    Route list =
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            return WebServer.Resp.json(200, svc.history().list().toString());
          }
        };
    r.get("/api/history", list);
    r.post("/api/history", list);
    r.post(
        "/api/history/delete",
        new Route() {
          @Override
          public WebServer.Resp handle(Request q) {
            boolean all = "1".equals(q.params.get("all"));
            return WebServer.Resp.json(
                200, svc.history().delete(all, Json.num(q.params.get("i"), -1)).toString());
          }
        });
  }

  private WebServer.Resp geocode(String q, boolean wide) {
    if (q == null || q.trim().length() < MIN_QUERY) {
      return Json.error(400, "addressTooShort");
    }
    if (q.length() > MAX_QUERY) {
      return Json.error(400, "addressTooLong");
    }
    double[] pos = svc.location().current(svc.state(), System.currentTimeMillis(), false);
    try {
      return WebServer.Resp.json(200, AddressSearch.search(svc, q.trim(), pos, wide));
    } catch (Exception e) {
      return Json.refused(502, I18n.t("searchFailed") + e.getMessage());
    }
  }

  private WebServer.Resp navigate(Request q) {
    if (svc.perf().on()) {
      return Json.error(409, "unavailableDuringPerformanceMeasurement");
    }
    double lat;
    double lon;
    try {
      lat = Double.parseDouble(q.params.get("lat"));
      lon = Double.parseDouble(q.params.get("lon"));
    } catch (Exception e) {
      return Json.error(400, "invalidCoordinates");
    }
    int res = svc.maps().navigate(lat, lon, q.param("label", ""));
    if (res == MapsBridge.NO_OVERLAY) {
      return Json.error(409, "allowDisplayOverOther", "maps");
    }
    if (res == MapsBridge.NO_MAPS) {
      return Json.error(500, "googleMapsNotFound", "maps");
    }
    return WebServer.Resp.json(200, "{\"ok\":true,\"maps\":true}");
  }

  /**
   * Test d'affichage : une seule trame, valeurs fixes (250 m, « Rue du Centre », limite 50, 3 km,
   * arrivée +10 min) ; le tableau de bord la masque seul (~15 s).
   */
  private WebServer.Resp test(int man, String letters) {
    boolean raw = letters != null && !letters.isEmpty();
    if (raw && !DashLetters.testable(letters)) {
      return Json.error(400, "displayTestLettersOnly");
    }
    long eta = System.currentTimeMillis() + TEST_ETA_MS;
    String text =
        raw ? letters : SpeedLimit.layout(TEST_LIMIT, "Rue du Centre", null, Lang.now(), I18n.mph);
    ZeroBle ble = svc.ble();
    boolean ready = ble.isReady();
    BikeState st = svc.state();
    synchronized (st) {
      if (st.navActive) {
        return Json.error(409, "unavailableDuringGuidance");
      }
      st.prevText = text;
      st.prevManeuver = man;
      st.prevDistM = TEST_DIST_M;
      st.prevDestM = TEST_DEST_M;
      st.prevEta = eta;
      st.prevSent = ready;
    }
    if (!ready) {
      return Json.error(409, "bikeNotConnected");
    }
    ble.sendNav(
        Proto.frame(Proto.T_NAV, Proto.navRaw(man, TEST_DIST_M, text, TEST_DEST_M, eta)), 0);
    svc.log(I18n.t("displayTestSentIcon") + man + (raw ? " · " + text : "") + I18n.t("oneFrame"));
    return Json.ok();
  }
}
