package com.zerogen3.relay.service;

import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;

/**
 * Position du téléphone (relais en plein régime seulement) et choix de la position : téléphone si
 * récente, sinon moto. Trois sources Android : puce GPS, réseau (Wi-Fi, antennes) et passive
 * (positions demandées par les autres applis, dont Google Maps) ; la plus récente précise à 50 m.
 */
public final class PhoneLocation {
  /** Position du téléphone jugée récente : 20 s. */
  public static final long FRESH_MS = 20000;

  /** Précision maximale acceptée (m) : au-delà, la rue voisine pourrait être prise. */
  public static final float MAX_ACCURACY_M = 50;

  /** Origine de la position (ligne d'état de la page). */
  public static final String SRC_GPS = "gps";

  public static final String SRC_NETWORK = "network";
  public static final String SRC_PASSIVE = "passive";
  public static final String SRC_BIKE = "bike";

  static final long MIN_TIME_MS = 3000;
  static final float MIN_DIST_M = 15;
  static final String[] PROVIDERS = {
    LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER
  };
  static final String[] SOURCES = {SRC_GPS, SRC_NETWORK, SRC_PASSIVE};

  private final LocationManager manager;
  private final Looper looper;
  private final Logger log;
  private final LocationListener[] listeners = new LocationListener[PROVIDERS.length];
  private boolean on;
  private volatile double lat;
  private volatile double lon;
  private volatile long fixAt;
  private volatile String source = "";

  /** Crée le suivi (inactif). */
  public PhoneLocation(LocationManager manager, Looper looper, Logger log) {
    this.manager = manager;
    this.looper = looper;
    this.log = log;
    for (int i = 0; i < SOURCES.length; i++) {
      listeners[i] = listener(SOURCES[i]);
    }
  }

  private LocationListener listener(final String src) {
    return new LocationListener() {
      @Override
      public void onLocationChanged(Location l) {
        offer(
            l.getLatitude(),
            l.getLongitude(),
            l.hasAccuracy(),
            l.getAccuracy(),
            src,
            System.currentTimeMillis());
      }

      @Override
      public void onStatusChanged(String p, int s, Bundle b) {
        // sans objet
      }

      @Override
      public void onProviderEnabled(String p) {
        // sans objet
      }

      @Override
      public void onProviderDisabled(String p) {
        // sans objet
      }
    };
  }

  /** Nouvelle position d'une source ; gardée si sa précision est connue et de 50 m ou mieux. */
  public boolean offer(double la, double lo, boolean hasAcc, float accM, String src, long now) {
    if (!hasAcc || accM > MAX_ACCURACY_M) {
      return false;
    }
    lat = la;
    lon = lo;
    fixAt = now;
    source = src;
    return true;
  }

  /** Démarre les trois sources (toutes les 3 s ou 15 m). */
  public void start() {
    if (on || manager == null) {
      return;
    }
    int ok = 0;
    for (int i = 0; i < PROVIDERS.length; i++) {
      try {
        manager.requestLocationUpdates(PROVIDERS[i], MIN_TIME_MS, MIN_DIST_M, listeners[i], looper);
        ok++;
      } catch (SecurityException e) {
        log.log("Position " + SOURCES[i] + " non autorisée (localisation)");
      } catch (Exception e) {
        log.log("Position " + SOURCES[i] + " indisponible : " + e.getMessage());
      }
    }
    on = ok > 0;
  }

  /** Arrête les sources. */
  public void stop() {
    if (!on) {
      return;
    }
    for (LocationListener l : listeners) {
      try {
        manager.removeUpdates(l);
      } catch (Exception ignored) {
        // source déjà arrêtée par le système
      }
    }
    on = false;
  }

  /** Dernière position du téléphone si elle date de moins de maxAgeMs, sinon null. */
  public double[] phone(long now, long maxAgeMs) {
    if (now - fixAt < maxAgeMs) {
      return new double[] {lat, lon};
    }
    return null;
  }

  /**
   * Position du téléphone (moins de 20 s), sinon GPS de la moto si sa dernière trame Live est
   * récente, sinon null. strict : Live de moins de 20 s ; sinon : de 20 s au plus.
   */
  public double[] current(BikeState st, long now, boolean strict) {
    double[] p = phone(now, FRESH_MS);
    if (p != null) {
      return p;
    }
    synchronized (st) {
      long age = now - st.lastLive;
      boolean fresh = strict ? age < FRESH_MS : age <= FRESH_MS;
      if (!st.gpsValid || !fresh) {
        return null;
      }
      return new double[] {st.lat, st.lon};
    }
  }

  /** Origine de la position que current() donnerait (SRC_…), "" si aucune. */
  public String source(BikeState st, long now) {
    if (phone(now, FRESH_MS) != null) {
      return source;
    }
    return current(st, now, false) != null ? SRC_BIKE : "";
  }
}
