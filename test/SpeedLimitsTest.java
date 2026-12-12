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
  static final String[] ACCEPT = new String[1], UA = new String[1];
  static final Logger L = new Logger() { public void log(String l) { LOG.add(l); } };
  static int calls; static int answer = 50; static Exception fail; static String skip = "";
  static final SpeedLimits.Source SRC = new SpeedLimits.Source() {
    public SpeedLimitFetcher.Result fetch(double lat, double lon) throws Exception {
      calls++; if (fail != null) throw fail; return new SpeedLimitFetcher.Result(answer, "overpass.private.coffee", skip);
    }
  };

  static void at(BikeState st, double lat, double lon, long now) {
    st.gpsValid = true; st.lat = lat; st.lon = lon; st.lastLive = now;
  }

  static boolean at2(BikeState st, long now) { st.gpsValid = true; st.lat = 45; st.lon = -0.5; st.lastLive = now; return true; }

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
    // serveur qui répond « OK » avec un message d'erreur XML : échec, serveur suivant
    String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE html><html><head><title>OSM3S Response</title></head><body><p>The data included in this document is from www.openstreetmap.org.</p><p><strong style=\"color:#FF0000\">Error</strong>: runtime error: Query timed out in \"query\" at line 1 after 10 seconds.</p></body></html>";
    srv.createContext("/xml", x -> { byte[] b = xml.getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    String bad = "http://127.0.0.1:" + port + "/xml";
    r = Overpass.post(new String[] {bad, good}, "q", 3000);
    t("réponse XML : passage au serveur suivant", r.body.contains("elements") && r.skipped.contains("runtime error: Query timed out"));
    String why = "";
    try { Overpass.post(new String[] {bad, "http://127.0.0.1:1/b"}, "q", 2000); } catch (Exception e) { why = e.getMessage(); }
    System.out.println("  motif : " + why);
    r = Overpass.post(new String[] {bad, good}, "q", 3000);
    t("détail des essais avec durées", r.trace.startsWith("127.0.0.1:" + port + " : Error: runtime error") && r.trace.contains(" ms) ; 127.0.0.1:" + port + " : OK (") && r.trace.endsWith(" ms)"));
    srv.createContext("/hdr", x -> { ACCEPT[0] = x.getRequestHeaders().getFirst("Accept"); UA[0] = x.getRequestHeaders().getFirst("User-Agent"); byte[] b = "{}".getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
    Overpass.post(new String[] {"http://127.0.0.1:" + port + "/hdr"}, "q", 3000);
    t("en-têtes : Accept */* et User-Agent du relais", "*/*".equals(ACCEPT[0]) && UA[0] != null && UA[0].startsWith("ZeroGen3Relay/"));
    t("motif : chaque serveur et sa cause", why.startsWith("127.0.0.1:" + port + " : Error: runtime error") && why.contains(" ; 127.0.0.1:1 : "));
    t("extrait vide", Overpass.excerpt("<html></html>").equals("réponse vide"));
    srv.stop(0);
    // position : précision et origine
    PhoneLocation pl = new PhoneLocation(null, null, L); BikeState sb = new BikeState(); long n = t0;
    t("précision inconnue refusée", !pl.offer(44.8, -0.6, false, 0, PhoneLocation.SRC_NETWORK, n));
    t("précision 120 m refusée", !pl.offer(44.8, -0.6, true, 120, PhoneLocation.SRC_NETWORK, n) && pl.phone(n, 20000) == null);
    t("précision 30 m (réseau) acceptée", pl.offer(44.8, -0.6, true, 30, PhoneLocation.SRC_NETWORK, n) && "network".equals(pl.source(sb, n)));
    t("plus récente : passive (Maps)", pl.offer(44.81, -0.6, true, 8, PhoneLocation.SRC_PASSIVE, n + 2000) && "passive".equals(pl.source(sb, n + 3000)) && pl.current(sb, n + 3000, false)[0] == 44.81);
    t("position trop vieille : moto si récente", (at2(sb, n + 30000)) && "bike".equals(pl.source(sb, n + 30000)));
    sb.gpsValid = false; t("aucune position", "".equals(pl.source(sb, n + 30000)));
    // 0.9.26 : journal de la position et ordre des positions
    LOG.clear(); PhoneLocation pj = new PhoneLocation(null, null, L);
    pj.offer(1, 1, true, 200, PhoneLocation.SRC_NETWORK, n); pj.offer(1, 1, true, 300, PhoneLocation.SRC_NETWORK, n + 1000);
    t("refus journalisé une fois par source", LOG.size() == 1 && LOG.get(0).equals("Position réseau refusée : précision 200 m (50 m au plus)"));
    pj.offer(1, 1, false, 0, PhoneLocation.SRC_GPS, n);
    t("précision inconnue journalisée", LOG.size() == 2 && LOG.get(1).equals("Position GPS refusée : précision inconnue (50 m au plus)"));
    pj.offer(2, 2, true, 12.4f, PhoneLocation.SRC_PASSIVE, n + 5000); pj.offer(3, 3, true, 8, PhoneLocation.SRC_GPS, n + 6000);
    t("première position journalisée une seule fois", LOG.size() == 3 && LOG.get(2).equals("Position du téléphone : via les autres applis, précision 12 m"));
    t("position plus ancienne ignorée", !pj.offer(4, 4, true, 5, PhoneLocation.SRC_NETWORK, n + 1000) && pj.phone(n + 6000, 20000)[0] == 3);
    t("immobile : pas de distance minimale", PhoneLocation.MIN_DIST_M == 0 && PhoneLocation.MIN_TIME_MS == 3000);
    t("compteur 133 remis à zéro au contact", ble133());
    BikeState s3 = new BikeState(); PhoneLocation pl3 = new PhoneLocation(null, null, L);
    SpeedLimits s4 = new SpeedLimits(s3, pl3, new Exec(true), L, SRC);
    skip = "overpass.private.coffee : Error: runtime error"; fail = null; answer = 70;
    pl3.offer(44.9, -0.5, true, 5, PhoneLocation.SRC_PASSIVE, System.currentTimeMillis()); LOG.clear(); s4.tick(System.currentTimeMillis());
    s4.fill(s3, true);
    t("état : origine de la position", "passive".equals(s3.limPos) && s3.toJson(true).contains("\"limPos\":\"passive\""));
    t("journal : secours et motif du premier", LOG.size() == 2 && LOG.get(0).equals("Limite de vitesse : réponse de overpass.private.coffee (overpass.private.coffee : Error: runtime error)") && LOG.get(1).equals("Limite de vitesse : 70 km/h (overpass.private.coffee)"));
    t("ordre des serveurs (0.9.27)", Overpass.ENDPOINTS[0].contains("overpass-api.de") && Overpass.ENDPOINTS[1].contains("private.coffee"));
    // 0.9.27 : une ligne par changement d'état
    LOG.clear(); BikeState s5 = new BikeState(); PhoneLocation pl5 = new PhoneLocation(null, null, L);
    SpeedLimits s6 = new SpeedLimits(s5, pl5, new Exec(true), L, SRC); long m = t0 + 1000000;
    s6.logState(SpeedLimits.S_OFF, 0, m); s6.logState(SpeedLimits.S_OK, 50, m); s6.logState(SpeedLimits.S_OK, 50, m + 5000);
    s6.logState(SpeedLimits.S_SEARCH, 0, m + 6000); s6.logState(SpeedLimits.S_OK, 70, m + 7000); s6.logState(SpeedLimits.S_NONE, 0, m + 8000);
    s6.logState(SpeedLimits.S_ERROR, 0, m + 9000); s6.logState(SpeedLimits.S_GPS, 0, m + 10000);
    t("états journalisés une fois chacun", String.join("|", LOG).equals("Limite de vitesse : suspendue (relais sur batterie)|Limite de vitesse : 50 km/h|Limite de vitesse : 70 km/h|Limite de vitesse : pas de limite renseignée pour cette voie"));
    LOG.clear(); s6.tick(m + 20000); s6.logState(SpeedLimits.S_GPS, 0, m + 50000);
    t("attente de position : pas avant 60 s", LOG.isEmpty());
    s6.logState(SpeedLimits.S_GPS, 0, m + 81000); s6.logState(SpeedLimits.S_GPS, 0, m + 90000);
    t("attente de position : après 60 s, une fois", LOG.size() == 1 && LOG.get(0).equals("Limite de vitesse : en attente de position (aucune source depuis 60 s)"));
    // journal détaillé
    LOG.clear(); BikeState s7 = new BikeState(); PhoneLocation pl7 = new PhoneLocation(null, null, L);
    SpeedLimits s8 = new SpeedLimits(s7, pl7, new Exec(true), L, SRC); fail = null; skip = ""; answer = 50;
    pl7.offer(44.7, -0.6, true, 5, PhoneLocation.SRC_GPS, System.currentTimeMillis()); LOG.clear();
    s8.tick(System.currentTimeMillis()); boolean quiet = LOG.size() == 1 && LOG.get(0).startsWith("Limite de vitesse : réponse de");
    t("sans détail : pas de ligne par requête", quiet && !s8.verbose());
    s8.setVerbose(true); LOG.clear(); s8.tick(System.currentTimeMillis() + 20000);
    pl7.offer(44.71, -0.6, true, 5, PhoneLocation.SRC_GPS, System.currentTimeMillis() + 21000); LOG.clear(); s8.tick(System.currentTimeMillis() + 22000);
    t("détail : une ligne par requête", LOG.size() == 1 && LOG.get(0).equals("Limite de vitesse (détail) : overpass.private.coffee ; 0 voie(s), 50 km/h"));
    fail = new Exception("HTTP 406"); pl7.offer(44.72, -0.6, true, 5, PhoneLocation.SRC_GPS, System.currentTimeMillis() + 40000); LOG.clear(); s8.tick(System.currentTimeMillis() + 40000);
    pl7.offer(44.72, -0.6, true, 5, PhoneLocation.SRC_GPS, System.currentTimeMillis() + 75000); s8.tick(System.currentTimeMillis() + 75000);
    t("détail : chaque échec", LOG.size() == 2 && LOG.get(0).startsWith("Limite de vitesse indisponible : HTTP 406") && LOG.get(1).equals("Limite de vitesse (détail) : échec : HTTP 406"));
    fail = null;
    t("nom du serveur", Overpass.host("https://overpass.private.coffee/api/interpreter").equals("overpass.private.coffee"));
    System.out.println("SpeedLimitsTest : " + ok + " OK, " + ko + " échec(s)");
    if (ko > 0) System.exit(1);
  }

  static boolean ble133() {
    try {
      java.lang.reflect.Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true);
      sun.misc.Unsafe u = (sun.misc.Unsafe) uf.get(null);
      Object b = u.allocateInstance(com.zerogen3.relay.ble.ZeroBle.class);
      java.lang.reflect.Field f = b.getClass().getDeclaredField("fails133"); f.setAccessible(true);
      java.lang.reflect.Method m = b.getClass().getMethod("setPowered", boolean.class);
      f.setInt(b, 7); m.invoke(b, false); boolean keptOff = f.getInt(b) == 7;
      m.invoke(b, true); boolean reset = f.getInt(b) == 0;
      f.setInt(b, 4); m.invoke(b, true); boolean keptOn = f.getInt(b) == 4;
      return keptOff && reset && keptOn;
    } catch (Exception e) { System.out.println(e); return false; }
  }
}
