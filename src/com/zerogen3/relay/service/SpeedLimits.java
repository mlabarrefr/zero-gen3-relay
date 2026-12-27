package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Geo;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.ui.I18n;
import java.util.concurrent.ExecutorService;

/**
 * Limite de vitesse OpenStreetMap (Overpass) à la position actuelle, relue tous les 150 m. Elle
 * reste valable tant que le téléphone est à moins de 150 m du lieu de la dernière recherche
 * réussie.
 */
public final class SpeedLimits {
  static final long MIN_GAP_MS = 15000;
  static final long RETRY_MS = 30000;
  static final long FRESH_MS = 90000;
  static final double MIN_MOVE_M = 150;
  static final long NO_POS_LOG_MS = 60000;

  /** États affichés sur la page (Admin → Moto). */
  public static final String S_OK = "ok";

  public static final String S_OFF = "off";
  public static final String S_GPS = "gps";
  public static final String S_ERROR = "error";
  public static final String S_NONE = "none";
  public static final String S_SEARCH = "search";

  /** Source de la limite (Overpass ; remplaçable pour les tests). */
  public interface Source {
    /** Limite à cette position ; exception si la source ne répond pas. */
    SpeedLimitFetcher.Result fetch(double lat, double lon) throws Exception;
  }

  private static final Source OVERPASS =
      new Source() {
        @Override
        public SpeedLimitFetcher.Result fetch(double lat, double lon) throws Exception {
          return SpeedLimitFetcher.fetch(lat, lon);
        }
      };

  private final BikeState st;
  private final PhoneLocation location;
  private final ExecutorService net;
  private final Logger log;
  private final Source source;
  private double lastLat;
  private double lastLon;
  private long lastAt;
  private volatile boolean hasPos;
  private volatile boolean failed;
  private volatile String error = "";
  private volatile String server = "";
  private volatile int kmh;
  private volatile long okAt;
  private volatile long freshAt;
  private volatile double okLat;
  private volatile double okLon;
  private volatile boolean verbose;
  private volatile long noPosSince;
  private String lastKey = "";

  /** Crée le suivi de limite. */
  public SpeedLimits(BikeState st, PhoneLocation location, ExecutorService net, Logger log) {
    this(st, location, net, log, OVERPASS);
  }

  /** Suivi avec une autre source (tests). */
  public SpeedLimits(
      BikeState st, PhoneLocation location, ExecutorService net, Logger log, Source source) {
    this.st = st;
    this.location = location;
    this.net = net;
    this.log = log;
    this.source = source;
  }

  /** Journal détaillé : chaque requête, serveurs essayés, durées, nombre de voies et limite. */
  public void setVerbose(boolean on) {
    verbose = on;
  }

  /** Journal détaillé actif. */
  public boolean verbose() {
    return verbose;
  }

  /** Limite valable (lue il y a moins de 90 s, ou téléphone resté sur place), sinon 0. */
  public int current() {
    return current(System.currentTimeMillis());
  }

  /** Même chose à l'instant now. */
  public int current(long now) {
    return kmh > 0 && now - freshAt < FRESH_MS ? kmh : 0;
  }

  /**
   * Toutes les 5 s, contact mis : nouvelle requête si 150 m parcourus (15 s minimum), ou toutes les
   * 30 s après un échec.
   */
  public void tick() {
    tick(System.currentTimeMillis());
  }

  /** Même chose à l'instant now. */
  public void tick(long now) {
    double[] p = location.current(st, now, false);
    hasPos = p != null;
    if (p == null) {
      noPosSince = noPosSince == 0 ? now : noPosSince;
      return;
    }
    noPosSince = 0;
    if (okAt > 0 && !failed && Geo.dist(p[0], p[1], okLat, okLon) < MIN_MOVE_M) {
      freshAt = now; // toujours sur place : la limite lue reste valable
    }
    if (!due(p, now)) {
      return;
    }
    lastAt = now;
    lastLat = p[0];
    lastLon = p[1];
    final double qlat = p[0];
    final double qlon = p[1];
    net.execute(
        new Runnable() {
          @Override
          public void run() {
            fetch(qlat, qlon);
          }
        });
  }

  private boolean due(double[] p, long now) {
    if (lastAt == 0) {
      return true;
    }
    if (failed) {
      return now - lastAt >= RETRY_MS;
    }
    return now - lastAt >= MIN_GAP_MS && Geo.dist(p[0], p[1], lastLat, lastLon) >= MIN_MOVE_M;
  }

  private void fetch(double lat, double lon) {
    try {
      SpeedLimitFetcher.Result r = source.fetch(lat, lon);
      kmh = r.kmh;
      okLat = lat;
      okLon = lon;
      long now = System.currentTimeMillis();
      okAt = now;
      freshAt = now;
      if (failed || !r.server.equals(server)) {
        String why = r.skipped.isEmpty() ? "" : " (" + r.skipped + ")";
        log.log(
            I18n.t("Limite de vitesse : réponse de ", "Speed limit: reply from ")
                + shown(r.server)
                + why);
      }
      server = r.server;
      failed = false;
      if (verbose) {
        log.log(detail(r));
      }
    } catch (Exception e) {
      if (verbose && failed) {
        log.log(
            I18n.t("Limite de vitesse (détail) : échec : ", "Speed limit (details): failed: ")
                + e.getMessage());
      }
      if (!failed) {
        log.log(
            I18n.t("Limite de vitesse indisponible : ", "Speed limit unavailable: ")
                + e.getMessage()
                + I18n.t(" (nouvel essai toutes les 30 s)", " (trying again every 30 s)"));
      }
      error = String.valueOf(e.getMessage());
      failed = true;
    }
  }

  private static String detail(SpeedLimitFetcher.Result r) {
    return I18n.t("Limite de vitesse (détail) : ", "Speed limit (details): ")
        + r.trace
        + " ; "
        + r.ways
        + I18n.t(" voie(s), ", " road(s), ")
        + (r.kmh > 0 ? r.kmh + " km/h" : I18n.t("aucune limite", "no limit"));
  }

  /** État pour la page ; active : relais en plein régime (recherche permise). */
  public String status(boolean active, long now) {
    if (!active) {
      return S_OFF;
    }
    if (!hasPos) {
      return S_GPS;
    }
    if (failed) {
      return S_ERROR;
    }
    if (current(now) > 0) {
      return S_OK;
    }
    return okAt > 0 && now - freshAt < FRESH_MS ? S_NONE : S_SEARCH;
  }

  /** Recopie l'état dans st (appelant : synchronized (st)). */
  public void fill(BikeState s, boolean active) {
    long now = System.currentTimeMillis();
    s.speedLimit = current(now);
    s.limStatus = status(active, now);
    s.limServer = server;
    s.limAgeS = okAt > 0 ? (int) ((now - okAt) / 1000) : -1;
    s.limError = failed ? error : "";
    s.limRetryS = failed ? (int) Math.max(0, (RETRY_MS - (now - lastAt)) / 1000) : 0;
    s.limPos = location.source(s, now);
    logState(s.limStatus, s.speedLimit, now);
  }

  /** Une ligne de journal à chaque changement d'état (les échecs sont journalisés par fetch). */
  void logState(String state, int v, long now) {
    if (S_SEARCH.equals(state)) {
      return; // passage bref entre deux états
    }
    if (S_GPS.equals(state) && (noPosSince == 0 || now - noPosSince < NO_POS_LOG_MS)) {
      return;
    }
    String key = S_OK.equals(state) ? state + v : state;
    if (key.equals(lastKey)) {
      return;
    }
    lastKey = key;
    String line = stateLine(state, v);
    if (line != null) {
      String src = S_OK.equals(state) && !server.isEmpty() ? " (" + shown(server) + ")" : "";
      log.log(I18n.t("Limite de vitesse : ", "Speed limit: ") + line + src);
    }
  }

  /** Source affichée dans le journal (le nom interne des zones hors ligne reste en français). */
  private static String shown(String server) {
    return LimitZones.SOURCE.equals(server) ? I18n.t(server, "offline zone") : server;
  }

  static String stateLine(String state, int v) {
    if (S_OK.equals(state)) {
      return v + " km/h";
    }
    if (S_NONE.equals(state)) {
      return I18n.t("pas de limite renseignée pour cette voie", "no limit recorded for this road");
    }
    if (S_GPS.equals(state)) {
      return I18n.t(
          "en attente de position (aucune source depuis 60 s)",
          "waiting for a position (no source for 60 s)");
    }
    return S_OFF.equals(state)
        ? I18n.t("suspendue (relais sur batterie)", "suspended (relay on battery)")
        : null;
  }
}
