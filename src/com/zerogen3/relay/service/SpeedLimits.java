package com.zerogen3.relay.service;

import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;
import com.zerogen3.relay.model.SpeedLimit;
import java.util.concurrent.ExecutorService;

/** Limite de vitesse OpenStreetMap (Overpass) à la position actuelle, relue tous les 150 m. */
public final class SpeedLimits {
  static final long MIN_GAP_MS = 15000;
  static final long RETRY_MS = 30000;
  static final long FRESH_MS = 90000;
  static final double MIN_MOVE_M = 150;

  private final BikeState st;
  private final PhoneLocation location;
  private final ExecutorService net;
  private final Logger log;
  private double lastLat;
  private double lastLon;
  private long lastAt;
  private volatile boolean failed;
  private volatile int kmh;
  private volatile long kmhAt;

  /** Crée le suivi de limite. */
  public SpeedLimits(BikeState st, PhoneLocation location, ExecutorService net, Logger log) {
    this.st = st;
    this.location = location;
    this.net = net;
    this.log = log;
  }

  /** Limite lue il y a moins de 90 s, sinon 0. */
  public int current() {
    boolean fresh = kmh > 0 && System.currentTimeMillis() - kmhAt < FRESH_MS;
    return fresh ? kmh : 0;
  }

  /**
   * Toutes les 5 s, contact mis : nouvelle requête si 150 m parcourus (15 s minimum), ou toutes les
   * 30 s après un échec.
   */
  public void tick() {
    long now = System.currentTimeMillis();
    double[] p = location.current(st, now, false);
    if (p == null || !due(p, now)) {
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
    return now - lastAt >= MIN_GAP_MS
        && SpeedLimit.dist(p[0], p[1], lastLat, lastLon) >= MIN_MOVE_M;
  }

  private void fetch(double lat, double lon) {
    try {
      int k = SpeedLimitFetcher.fetch(lat, lon);
      kmh = k;
      kmhAt = System.currentTimeMillis();
      if (failed) {
        log.log("Limite de vitesse : de nouveau disponible");
      }
      failed = false;
    } catch (Exception e) {
      if (!failed) {
        log.log(
            "Limite de vitesse indisponible : "
                + e.getMessage()
                + " (nouvel essai toutes les 30 s)");
      }
      failed = true;
    }
  }
}
