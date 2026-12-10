package com.zerogen3.relay.service;

import com.sun.net.httpserver.HttpServer;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

/** Limite de vitesse : limite gardée à l'arrêt, états affichés, serveur Overpass de secours. */
public class SpeedLimitsTest {
  static int ok = 0, ko = 0;
  static void t(String n, boolean c) { if (c) ok++; else { ko++; System.out.println("ÉCHEC " + n); } }

  /** Exécute tout de suite (run = true) ou garde la tâche en attente. */
  static final class Exec extends AbstractExecutorService {
    final boolean run; final List<Runnable> queued = new ArrayList<Runnable>();
    Exec(boolean run) { this.run = run; }
    public void execute(Runnable r) { if (run) r.run(); else queued.add(r); }
    public void shutdown() {}
    public List<Runnable> shutdownNow() { return Collections.emptyList(); }
    public boolean isShutdown() { return false; }
    public boolean isTerminated() { return false; }
    public boolean awaitTermination(long t, TimeUnit u) { return true; }
  }

  static final List<String> LOG = new ArrayList<String>();
  static final Logger L = new Logger() { public void log(String l) { LOG.add(l); } };
  static int calls; static int answer = 50; static Exception fail;
  static final SpeedLimits.Source SRC = new SpeedLimits.Source() {
    public SpeedLimitFetcher.Result fetch(double lat, double lon) throws Exception {
      calls++; if (fail != null) throw fail; return new SpeedLimitFetcher.Result(answer, "overpass.private.coffee");
    }
  };

  static void at(BikeState st, double lat, double lon, long now) {
    st.gpsValid = true; st.lat = lat; st.lon = lon; st.lastLive = now;
  }

  public static void main(String[] a) throws Exception {
    long t0 = System.currentTimeMillis();
    BikeState st = new BikeState();
    PhoneLocation loc = new PhoneLocation(null, null, L);
    SpeedLimits sl = new SpeedLimits(st, loc, new Exec(true), L, SRC);
    at(st, 44.80, -0.60, t0); sl.tick(t0);
    t("première recherche", calls == 1 && sl.current(t0) == 50 && SpeedLimits.S_OK.equals(sl.status(true, t0)));
    t("journal : serveur", LOG.contains("Limite de vitesse : réponse de overpass.private.coffee"));
    boolean kept = true;
    for (long s = 5; s <= 300; s += 5) { long n = t0 + s * 1000; at(st, 44.80, -0.60, n); sl.tick(n); kept &= sl.current(n) == 50; }
    t("immobile 5 min : limite gardée", kept);
    t("immobile 5 min : aucune nouvelle requête", calls == 1);
    long n2 = t0 + 305000; at(st, 44.80 + 200 / 111000.0, -0.60, n2); sl.tick(n2);
    t("200 m plus loin : nouvelle recherche", calls == 2);
    // ancien comportement : sans nouvelle position (pas de tick), la limite expire après 90 s
    t("sans tick depuis 91 s : limite expirée", sl.current(n2 + 91000) == 0);
    // états
    t("sur batterie : suspendue", SpeedLimits.S_OFF.equals(sl.status(false, n2)));
    st.gpsValid = false; sl.tick(n2 + 5000);
    t("sans position : attente GPS", SpeedLimits.S_GPS.equals(sl.status(true, n2 + 5000)));
    BikeState st2 = new BikeState(); Exec lazy = new Exec(false);
    SpeedLimits s2 = new SpeedLimits(st2, new PhoneLocation(null, null, L), lazy, L, SRC);
    at(st2, 44.8, -0.6, t0); s2.tick(t0);
    t("requête partie, pas de réponse : recherche en cours", SpeedLimits.S_SEARCH.equals(s2.status(true, t0)) && lazy.queued.size() == 1);
    fail = new java.net.SocketTimeoutException("timeout"); lazy.queued.get(0).run();
    t("serveurs en panne : erreur", SpeedLimits.S_ERROR.equals(s2.status(true, t0)));
    s2.fill(st2, true);
    t("erreur recopiée (timeout, nouvel essai ≤ 30 s)", "timeout".equals(st2.limError) && st2.limRetryS > 0 && st2.limRetryS <= 30 && "error".equals(st2.limStatus));
    t("journal : indisponible", LOG.contains("Limite de vitesse indisponible : timeout (nouvel essai toutes les 30 s)"));
    fail = null; answer = 0; long n3 = t0 + 31000; at(st2, 44.8, -0.6, n3); s2.tick(n3); lazy.queued.get(1).run();
    t("route sans limite : pas de limite renseignée", SpeedLimits.S_NONE.equals(s2.status(true, n3)) && s2.current(n3) == 0);
    t("journal : de retour", LOG.get(LOG.size() - 1).equals("Limite de vitesse : réponse de overpass.private.coffee"));
    s2.fill(st2, true);
    t("JSON de l'état", st2.toJson(true).contains("\"limStatus\":\"none\"") && st2.toJson(true).contains("\"limServer\":\"overpass.private.coffee\""));
    // Overpass : premier serveur injoignable, second qui répond
    HttpServer srv = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    srv.createContext("/api/interpreter", x -> { byte[] b = "{\"elements\":[]}".getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    srv.start(); int port = srv.getAddress().getPort();
    String good = "http://127.0.0.1:" + port + "/api/interpreter";
    Overpass.Reply r = Overpass.post(new String[] {"http://127.0.0.1:1/api/interpreter", good}, "[out:json];", 3000);
    t("secours : second serveur", r.server.equals("127.0.0.1:" + port) && r.body.contains("elements"));
    r = Overpass.post(new String[] {good, "http://127.0.0.1:1/x"}, "[out:json];", 3000);
    t("premier serveur prioritaire", r.server.equals("127.0.0.1:" + port));
    boolean threw = false;
    try { Overpass.post(new String[] {"http://127.0.0.1:1/a", "http://127.0.0.1:2/b"}, "q", 2000); } catch (Exception e) { threw = true; }
    t("aucun serveur : erreur", threw);
    srv.stop(0);
    t("ordre des serveurs", Overpass.ENDPOINTS[0].contains("private.coffee") && Overpass.ENDPOINTS[1].contains("overpass-api.de"));
    t("nom du serveur", Overpass.host("https://overpass.private.coffee/api/interpreter").equals("overpass.private.coffee"));
    System.out.println("SpeedLimitsTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }
}
