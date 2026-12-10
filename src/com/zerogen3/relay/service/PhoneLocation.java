package com.zerogen3.relay.service;

import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import com.zerogen3.relay.model.BikeState;
import com.zerogen3.relay.model.Logger;

/**
 * GPS du téléphone (contact mis seulement) et choix de la position : téléphone si récent, sinon
 * moto.
 */
public final class PhoneLocation {
  /** Position du téléphone jugée récente : 20 s. */
  public static final long FRESH_MS = 20000;

  static final long MIN_TIME_MS = 3000;
  static final float MIN_DIST_M = 15;

  private final LocationManager manager;
  private final Looper looper;
  private final Logger log;
  private boolean on;
  private volatile double lat;
  private volatile double lon;
  private volatile long fixAt;

  private final LocationListener listener =
      new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
          lat = l.getLatitude();
          lon = l.getLongitude();
          fixAt = System.currentTimeMillis();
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

  /** Crée le suivi (inactif). */
  public PhoneLocation(LocationManager manager, Looper looper, Logger log) {
    this.manager = manager;
    this.looper = looper;
    this.log = log;
  }

  /** Démarre le GPS du téléphone (toutes les 3 s ou 15 m). */
  public void start() {
    if (on || manager == null) {
      return;
    }
    try {
      manager.requestLocationUpdates(
          LocationManager.GPS_PROVIDER, MIN_TIME_MS, MIN_DIST_M, listener, looper);
      on = true;
    } catch (SecurityException e) {
      log.log("GPS du téléphone non autorisé (localisation)");
    } catch (Exception e) {
      log.log("GPS du téléphone indisponible : " + e.getMessage());
    }
  }

  /** Arrête le GPS du téléphone. */
  public void stop() {
    if (!on) {
      return;
    }
    try {
      manager.removeUpdates(listener);
    } catch (Exception ignored) {
      // GPS déjà arrêté par le système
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
}
