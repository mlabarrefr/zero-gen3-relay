package com.zerogen3.relay.service;

/** Dernière position gardée du téléphone, figée (arrivée, 0.9.31). */
public final class GpsFix {
  final double lat;
  final double lon;
  final float accM;
  final long at;

  GpsFix(double lat, double lon, float accM, long at) {
    this.lat = lat;
    this.lon = lon;
    this.accM = accM;
    this.at = at;
  }

  /** Position de moins de maxAgeMs, précise à maxAccM près. */
  public boolean precise(long now, long maxAgeMs, float maxAccM) {
    return now - at < maxAgeMs && accM <= maxAccM;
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
