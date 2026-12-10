package com.zerogen3.relay.web;

import android.location.Address;
import android.location.Geocoder;
import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.ble.Proto;
import com.zerogen3.relay.ble.ZeroBle;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.SpeedLimit;
import com.zerogen3.relay.service.MapsBridge;
import com.zerogen3.relay.ui.I18n;
import java.util.List;
import java.util.Locale;

/** Guidage : recherche d'adresse, envoi à Maps, arrêt, test d'affichage, destinations récentes. */
final class NavApi {
  static final int MIN_QUERY = 3;
  static final int MAX_RESULTS = 5;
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
            return geocode(q.params.get("q"));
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
            return test(Json.num(q.params.get("maneuver"), 1));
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

  private WebServer.Resp geocode(String q) {
    if (q == null || q.trim().length() < MIN_QUERY) {
      return WebServer.Resp.json(400, "{\"error\":\"Adresse trop courte\"}");
    }
    if (!Geocoder.isPresent()) {
      return WebServer.Resp.json(
          500, "{\"error\":\"Service de géocodage absent sur ce téléphone\"}");
    }
    try {
      List<Address> res =
          new Geocoder(svc, Locale.FRANCE).getFromLocationName(q.trim(), MAX_RESULTS);
      StringBuilder sb = new StringBuilder("[");
      for (int i = 0; res != null && i < res.size(); i++) {
        if (i > 0) {
          sb.append(',');
        }
        address(sb, res.get(i));
      }
      return WebServer.Resp.json(200, sb.append(']').toString());
    } catch (Exception e) {
      return Json.error(502, "Géocodage impossible (réseau ?) : " + e.getMessage());
    }
  }

  private static void address(StringBuilder sb, Address a) {
    StringBuilder label = new StringBuilder();
    for (int k = 0; k <= a.getMaxAddressLineIndex(); k++) {
      if (k > 0) {
        label.append(", ");
      }
      label.append(a.getAddressLine(k));
    }
    sb.append("{\"label\":")
        .append(BikeState.q(label.toString()))
        .append(",\"lat\":")
        .append(String.format(Locale.US, "%.6f", a.getLatitude()))
        .append(",\"lon\":")
        .append(String.format(Locale.US, "%.6f", a.getLongitude()))
        .append('}');
  }

  private WebServer.Resp navigate(Request q) {
    double lat;
    double lon;
    try {
      lat = Double.parseDouble(q.params.get("lat"));
      lon = Double.parseDouble(q.params.get("lon"));
    } catch (Exception e) {
      return WebServer.Resp.json(400, "{\"error\":\"Coordonnées invalides\"}");
    }
    int res = svc.maps().navigate(lat, lon, q.param("label", ""));
    if (res == MapsBridge.NO_OVERLAY) {
      return WebServer.Resp.json(
          409,
          "{\"error\":\"Autoriser « Afficher par-dessus les autres apps » pour Zero Gen3 Relay sur"
              + " l'Android\",\"stage\":\"maps\"}");
    }
    if (res == MapsBridge.NO_MAPS) {
      return WebServer.Resp.json(
          500, "{\"error\":\"Google Maps introuvable sur l'Android\",\"stage\":\"maps\"}");
    }
    return WebServer.Resp.json(200, "{\"ok\":true,\"maps\":true}");
  }

  /**
   * Test d'affichage : une seule trame, valeurs fixes (250 m, « Rue du Centre », limite 50, 3 km,
   * arrivée +10 min) ; le tableau de bord la masque seul (~15 s).
   */
  private WebServer.Resp test(int man) {
    long eta = System.currentTimeMillis() + TEST_ETA_MS;
    String text = SpeedLimit.layout(TEST_LIMIT, "Rue du Centre", null, I18n.en, I18n.mph);
    ZeroBle ble = svc.ble();
    boolean ready = ble.isReady();
    BikeState st = svc.state();
    synchronized (st) {
      if (st.navActive) {
        return WebServer.Resp.json(409, "{\"error\":\"Indisponible pendant un guidage\"}");
      }
      st.prevText = text;
      st.prevManeuver = man;
      st.prevDistM = TEST_DIST_M;
      st.prevDestM = TEST_DEST_M;
      st.prevEta = eta;
      st.prevSent = ready;
    }
    if (!ready) {
      return WebServer.Resp.json(409, "{\"error\":\"Moto non connectée\"}");
    }
    ble.sendNav(
        Proto.frame(Proto.T_NAV, Proto.navPayload(man, TEST_DIST_M, text, "", TEST_DEST_M, eta)),
        0);
    svc.log("Test d'affichage envoyé (pictogramme " + man + ", une trame)");
    return Json.ok();
  }
}
