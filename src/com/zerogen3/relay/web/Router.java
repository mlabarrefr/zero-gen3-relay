package com.zerogen3.relay.web;

import com.zerogen3.relay.RelayService;
import com.zerogen3.relay.model.Access;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.service.HttpsServers;
import com.zerogen3.relay.ui.I18n;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

/**
 * Point d'entrée du serveur web : contrôle d'accès, pages, puis routes de l'API. Routes « toute
 * méthode », « GET » (les autres méthodes que POST) et « POST » ; une méthode autre que POST sur
 * une route inconnue reçoit 405.
 */
public final class Router implements WebServer.Handler {
  static final int TOO_MANY = 429;
  static final int MS_PER_S = 1000;

  private final RelayService svc;
  private Pages pages;
  private UpdateApi update;
  private final Map<String, Route> any = new HashMap<String, Route>();
  private final Map<String, Route> get = new HashMap<String, Route>();
  private final Map<String, Route> post = new HashMap<String, Route>();

  /** Routes du relais. */
  public Router(RelayService svc) {
    this.svc = svc;
  }

  /** Pages et routes, une fois les composants du relais créés. */
  public void init(Pages pages) {
    this.pages = pages;
    new StateApi(svc).register(this);
    new LogsApi(svc).register(this);
    new NavApi(svc).register(this);
    new AdminApi(svc).register(this);
    new ZonesApi(svc).register(this);
    new PerfApi(svc).register(this);
    new TripsApi(svc).register(this);
    update = new UpdateApi(svc);
    new RecoveryApi(svc).register(this);
    new FaultsApi(svc).register(this);
    update.register(this);
  }

  /** Route valable pour toutes les méthodes. */
  public void any(String path, Route r) {
    any.put(path, r);
  }

  /** Route pour les méthodes autres que POST. */
  public void get(String path, Route r) {
    get.put(path, r);
  }

  /** Route POST. */
  public void post(String path, Route r) {
    post.put(path, r);
  }

  @Override
  public void served(String path, long tlsMs, long totalMs) {
    if (path.equals("/") || path.equals("/index.html")) {
      svc.log(
          I18n.t(
                  "Page envoyée au téléphone client : connexion sécurisée ",
                  "Page sent to the client phone: secure connection ")
              + tlsMs
              + " ms, total "
              + totalMs
              + " ms");
    }
  }

  @Override
  public WebServer.Resp authorize(
      String method, String path, Map<String, String> headers, InetAddress from, boolean secure) {
    if (!Access.hostOk(headers.get("host"), HttpsServers.ipSet())) {
      return WebServer.Resp.json(403, "{\"error\":\"hote\"}"); // rattachement DNS
    }
    boolean lo = from != null && from.isLoopbackAddress();
    if (!secure && !lo && !svc.legacyHttp()) { // HTTP 8080 : installation seulement
      return installOnly(path);
    }
    if (!path.startsWith("/api/")) {
      return null; // la page elle-même
    }
    if (path.equals("/api/pair")) {
      return pairAllowed(method);
    }
    return checkApi(headers, from, lo);
  }

  private WebServer.Resp checkApi(Map<String, String> headers, InetAddress from, boolean lo) {
    String ip = from == null ? "?" : from.getHostAddress();
    boolean hot = onHotspot();
    Access.Verdict v =
        svc.access()
            .check(
                ip,
                lo,
                headers.get("x-token"),
                headers.get("x-app-token"),
                hot,
                System.currentTimeMillis());
    if (v.ok() && !lo) {
      firstClient(ip, hot);
    }
    return v.ok() ? null : deny(v);
  }

  private volatile boolean clientLogged;

  /** Première requête admise depuis le démarrage : adresse de l'iPhone au journal (0.9.32). */
  private void firstClient(String ip, boolean hot) {
    if (clientLogged) {
      return;
    }
    clientLogged = true;
    boolean phone = hot && Access.HOTSPOT_PHONE.equals(ip);
    svc.log(
        I18n.t(
                "Appli du relais : téléphone client à l'adresse ",
                "Relay app: client phone at address ")
            + ip
            + (phone
                ? I18n.t(
                    " (partage de connexion : accès sans code)",
                    " (hotspot: access without a code)")
                : I18n.t(" (accès par jeton)", " (access by token)")));
  }

  /** Relais sur le partage de connexion de l'iPhone (une adresse du réseau 172.20.10.0/28). */
  static boolean onHotspot() {
    for (String ip : HttpsServers.ipSet()) {
      if (ip.startsWith(Access.HOTSPOT_NET)) {
        return true;
      }
    }
    return false;
  }

  private static WebServer.Resp pairAllowed(String method) {
    return "POST".equals(method) ? null : WebServer.Resp.json(405, "{\"error\":\"POST attendu\"}");
  }

  private static WebServer.Resp installOnly(String path) {
    if (path.equals("/")
        || path.equals("/install")
        || path.equals("/relais.mobileconfig")
        || path.equals("/relais-ca.crt")) {
      return null;
    }
    return WebServer.Resp.json(403, "{\"error\":\"https\"}");
  }

  /** Refus d'accès : trop d'essais (avec délai) ou erreur. */
  static WebServer.Resp deny(Access.Verdict v) {
    if (v.code == TOO_MANY) {
      long retry = (v.retryMs + MS_PER_S - 1) / MS_PER_S;
      return WebServer.Resp.json(TOO_MANY, "{\"error\":\"trop_d_essais\",\"retry\":" + retry + "}");
    }
    return WebServer.Resp.json(v.code, "{\"error\":" + BikeState.q(v.error) + "}");
  }

  @Override
  public WebServer.Resp handle(
      String method,
      String path,
      Map<String, String> params,
      Map<String, String> headers,
      InetAddress from,
      boolean secure) {
    Request r = new Request(method, path, params, headers, from, secure);
    boolean installHome = path.equals("/") && !secure && !r.loopback() && !svc.legacyHttp();
    WebServer.Resp page = pages.handle(r, installHome);
    if (page != null || !path.startsWith("/api/")) {
      return page;
    }
    if (path.equals("/api/pair")) {
      return pair(r);
    }
    return api(r);
  }

  /** Chemin de l'envoi d'un extrait OSM (0.9.37). */
  public static final String UPLOAD = "/api/zones/gf/upload";

  @Override
  public WebServer.Resp upload(
      String path, java.io.InputStream in, long len, Map<String, String> headers) {
    if (UpdateApi.UPLOAD.equals(path)) {
      return update.receive(in, len);
    }
    if (!UPLOAD.equals(path)) {
      return null;
    }
    String no = svc.zones().geofabrik().receive(in, len, headers.get("x-file-name"));
    return no == null
        ? Json.msg(I18n.t("Fichier reçu : lecture en cours", "File received: being read"))
        : Json.error(409, no);
  }

  /** Route trouvée pour la méthode et le chemin. */
  public static final int FOUND = 0;

  /** Chemin connu ou inconnu, méthode refusée (405). */
  public static final int NOT_ALLOWED = 1;

  /** Aucune route (404). */
  public static final int NONE = 2;

  /**
   * Règle de méthode d'une route de l'API : FOUND, NOT_ALLOWED ou NONE. Partagée avec le relais de
   * test, pour qu'il applique exactement les mêmes règles.
   */
  public int match(String method, String path) {
    if (UPLOAD.equals(path) || UpdateApi.UPLOAD.equals(path)) {
      return "POST".equals(method) ? FOUND : NOT_ALLOWED;
    }
    if (any.containsKey(path)) {
      return FOUND;
    }
    if (!"POST".equals(method)) {
      return get.containsKey(path) ? FOUND : NOT_ALLOWED;
    }
    return post.containsKey(path) ? FOUND : NONE;
  }

  private WebServer.Resp api(Request r) {
    int m = match(r.method, r.path);
    if (m == NOT_ALLOWED) {
      return WebServer.Resp.json(405, "{\"error\":\"POST attendu\"}");
    }
    if (m == NONE) {
      return null;
    }
    Route route = any.get(r.path);
    if (route == null) {
      route = r.post() ? post.get(r.path) : get.get(r.path);
    }
    return route.handle(r);
  }

  /** Association du téléphone (code saisi une fois). */
  private WebServer.Resp pair(Request r) {
    String ip = r.ip();
    String[] out = new String[1];
    Access access = svc.access();
    boolean had = access.paired();
    Access.Verdict v =
        access.pair(ip, r.headers.get("x-pin"), svc.pin(), System.currentTimeMillis(), out);
    if (v.ok()) {
      svc.log(
          I18n.t("Téléphone associé (adresse ", "Phone paired (address ")
              + ip
              + (had
                  ? I18n.t(
                      ") : l'ancienne association est remplacée",
                      "): the previous pairing is replaced")
                  : ")"));
      return WebServer.Resp.json(200, "{\"ok\":true,\"token\":" + BikeState.q(out[0]) + "}");
    }
    if (v.code == TOO_MANY && "verrou".equals(v.error)) {
      svc.log(
          I18n.t("Association : trop d'essais depuis ", "Pairing: too many tries from ")
              + ip
              + I18n.t(", bloqué ", ", blocked for ")
              + (v.retryMs / 60000 + 1)
              + " min");
    } else if (v.code == 401) {
      svc.log(
          I18n.t("Association refusée (", "Pairing refused (")
              + ip
              + I18n.t(") : code faux (", "): wrong code (")
              + access.failCount(ip)
              + I18n.t(" échecs)", " failures)"));
    }
    return deny(v);
  }
}
