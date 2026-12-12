package com.zerogen3.relay.service;

/** Dernière position gardée du téléphone, figée (arrivée et vitesse GPS, 0.9.31). */
public final class GpsFix {
  final double lat;
  final double lon;
  final float accM;
  final float speedMs;
  final long at;

  GpsFix(double lat, double lon, float accM, float speedMs, long at) {
    this.lat = lat;
    this.lon = lon;
    this.accM = accM;
    this.speedMs = speedMs;
    this.at = at;
  }

  /** Position de moins de maxAgeMs, précise à maxAccM près. */
  public boolean precise(long now, long maxAgeMs, float maxAccM) {
    return now - at < maxAgeMs && accM <= maxAccM;
  }

  /** Vitesse en km/h si la position est précise et donne une vitesse, sinon -1. */
  public int speedKmh(long now, long maxAgeMs, float maxAccM) {
    return precise(now, maxAgeMs, maxAccM) && speedMs >= 0 ? Math.round(speedMs * 3.6f) : -1;
  }

  /** Latitude. */
  public double lat() {
    return lat;
  }

  /** Longitude. */
  public double lon() {
    return lon;
  }

  /** Précision (m). */
  public float accuracy() {
    return accM;
  }
}
