package com.zerogen3.relay.service;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import com.zerogen3.relay.model.Places;
import com.zerogen3.relay.model.Places.Place;
import com.zerogen3.relay.ui.I18n;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Recherche d'adresse du relais (0.9.35) : Geocoder d'Android (Google) puis Nominatim, 8 s au plus
 * chacun ; à moins de 100 km de la position du relais, ou sans limite (relance, position inconnue).
 */
public final class AddressSearch {
  /** Délai maximal par service. */
  static final long DEADLINE_MS = 8000;

  static final String GOOGLE = "Google";
  static final String OSM = "OpenStreetMap";

  private AddressSearch() {}

  /** Réponse JSON de /api/geocode ; pos null : sans limite. Erreur si aucun service ne répond. */
  public static String search(Context ctx, String q, double[] pos, boolean wide) throws Exception {
    int km = pos == null || wide ? 0 : Places.NEAR_KM;
    double[] box = km > 0 ? Places.box(pos[0], pos[1], km) : null;
    String fail = null;
    try {
      List<Place> l = Places.near(within(geocoder(ctx, box, q)), pos, km);
      if (!l.isEmpty()) {
        return Places.json(l, GOOGLE, km);
      }
    } catch (Exception e) {
      fail = GOOGLE + " : " + e.getMessage();
    }
    try {
      List<Place> l = Places.near(within(nominatim(box, q)), pos, km);
      return Places.json(l, OSM, km);
    } catch (Exception e) {
      if (fail != null) {
        throw new Exception(fail + " · " + OSM + " : " + e.getMessage(), e);
      }
      return Places.json(new ArrayList<Place>(), GOOGLE, km);
    }
  }

  private static Callable<List<Place>> geocoder(
      final Context ctx, final double[] box, final String q) {
    return new Callable<List<Place>>() {
      @Override
      public List<Place> call() throws Exception {
        if (!Geocoder.isPresent()) {
          throw new Exception(I18n.t("service absent", "service missing"));
        }
        Geocoder g = new Geocoder(ctx, Locale.getDefault());
        List<Address> res =
            box == null
                ? g.getFromLocationName(q, Places.FETCH)
                : g.getFromLocationName(q, Places.FETCH, box[0], box[1], box[2], box[3]);
        List<Place> out = new ArrayList<Place>();
        for (int i = 0; res != null && i < res.size(); i++) {
          Address a = res.get(i);
          out.add(new Place(label(a), a.getLatitude(), a.getLongitude()));
        }
        return out;
      }
    };
  }

  private static String label(Address a) {
    StringBuilder label = new StringBuilder();
    for (int k = 0; k <= a.getMaxAddressLineIndex(); k++) {
      label.append(k > 0 ? ", " : "").append(a.getAddressLine(k));
    }
    return label.toString();
  }

  private static Callable<List<Place>> nominatim(final double[] box, final String q) {
    return new Callable<List<Place>>() {
      @Override
      public List<Place> call() throws Exception {
        byte[] body = Http.get(Places.nominatimUrl(q, box, I18n.en ? "en" : "fr"));
        try (Reader r = new InputStreamReader(new ByteArrayInputStream(body), "UTF-8")) {
          return Places.fromNominatim(r);
        }
      }
    };
  }

  /** Lance le service dans son propre fil et l'abandonne après 8 s. */
  static List<Place> within(Callable<List<Place>> job) throws Exception {
    FutureTask<List<Place>> t = new FutureTask<List<Place>>(job);
    new Thread(t, "geocode").start();
    try {
      return t.get(DEADLINE_MS, TimeUnit.MILLISECONDS);
    } catch (java.util.concurrent.TimeoutException e) {
      t.cancel(true);
      throw new Exception(I18n.t("pas de réponse en 8 s", "no answer within 8 s"), e);
    } catch (java.util.concurrent.ExecutionException e) {
      Throwable c = e.getCause();
      throw new Exception(c != null ? c.getMessage() : e.getMessage(), e);
    }
  }
}
